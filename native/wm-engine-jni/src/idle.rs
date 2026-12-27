//! What the engine gives back while the keyboard is hidden, in four calls
//! `NativeEngine` makes at different times:
//!
//! - `trimIdle`: what the decoders keep for the next keystroke. The glide
//!   decoders keep the workspace their longest stroke grew (a column of
//!   samples per state, about 5 MB after a long one) and the tap decoder
//!   keeps the last buffer's search (over a megabyte after a long word).
//!   The correction walk keeps its workspaces. All are rebuilt by the next
//!   stroke or keystroke, which reads what it would have read with them kept.
//! - `releasePages`: the pages of the mapped files. One word typed reads the
//!   whole context model (10.5 MB for English), and the word lists and the
//!   n-gram pack are read whole within a few hundred words.
//! - `purgeFreed`: the free pages the allocator keeps to itself.
//! - `releaseCodePages`: the pages of the app's own code, which only it maps.

use std::io::BufRead;

use jni::objects::{JByteBuffer, JClass, JObjectArray, JString};
use jni::sys::jlong;
use jni::JNIEnv;
use memmap2::Mmap;

use crate::guard::{guarded, read};

/// Trims every thread's glide lane, the tap decoder's session and the
/// correction walk's workspaces. One in use at the time is trimmed by the
/// call using it once it is done. Returns the lanes trimmed now, whether the
/// session was, and the workspaces.
pub(crate) fn trim_idle() -> (usize, bool, usize) {
    (crate::glide::trim_lanes(), crate::decoder::trim_session(), crate::fuzzy::trim_workspaces())
}

/// `NativeEngine.nativeTrimIdle()`: [`trim_idle`].
#[no_mangle]
pub extern "system" fn Java_com_wasimaster_wmkeyboard_core_engine_NativeEngine_nativeTrimIdle(mut env: JNIEnv, _class: JClass) {
    guarded(&mut env, (), |_| {
        trim_idle();
        Some(())
    })
}

/// Takes the pages of `[address, address + len)` out of this process, and
/// says whether the kernel did. They stay in the page cache, so the next
/// read of one maps it again, from flash only if the cache has dropped it.
///
/// # Safety
///
/// The range must be a live read-only mapping of a file, starting where the
/// mapping starts, and none of its pages the process's own copy. On anonymous
/// memory (a heap block) the same call would throw the contents away and read
/// back zeros, and on such a copy the file's bytes.
#[cfg(unix)]
unsafe fn dont_need(address: *mut u8, len: usize) -> bool {
    libc::madvise(address.cast(), len, libc::MADV_DONTNEED) == 0
}

#[cfg(not(unix))]
unsafe fn dont_need(_address: *mut u8, _len: usize) -> bool {
    false
}

fn release(map: &Mmap) -> bool {
    // SAFETY: every `Mmap` the bridge holds is `Mmap::map` over a whole file,
    // and `map` keeps it mapped for the call. A thread reading it meanwhile
    // takes a page fault and reads the same bytes.
    unsafe { dont_need(map.as_ptr().cast_mut(), map.len()) }
}

/// Lets go of the pages of every mapping open here: context models,
/// punctuation models, word lists and n-gram packs. Nothing read from them is
/// dropped (a session's context, a rank table), and a word list held as a
/// copy of a heap trie is left alone. Returns the mappings let go of.
pub(crate) fn release_pages() -> usize {
    let mut released = 0;
    crate::lm::MODELS.for_each(|lm| released += release(lm.bytes()) as usize);
    crate::punct::MODELS.for_each(|model| released += release(model.bytes()) as usize);
    crate::dict::DICTS.for_each(|dict| released += dict.bytes().mapped().is_some_and(release) as usize);
    crate::dict::PACKS.for_each(|pack| released += release(pack.bytes()) as usize);
    released
}

/// `NativeEngine.nativeReleasePages(mappings)`: [`release_pages`], then the
/// same for the files Java mapped itself. A word list is mapped on both
/// sides, and a page either side still has mapped counts as in use.
#[no_mangle]
pub extern "system" fn Java_com_wasimaster_wmkeyboard_core_engine_NativeEngine_nativeReleasePages(
    mut env: JNIEnv,
    _class: JClass,
    mappings: JObjectArray,
) {
    guarded(&mut env, (), |env| {
        release_pages();
        for i in 0..env.get_array_length(&mappings).ok()? {
            let buffer = JByteBuffer::from(env.get_object_array_element(&mappings, i).ok()?);
            if let (Ok(address), Ok(len)) = (env.get_direct_buffer_address(&buffer), env.get_direct_buffer_capacity(&buffer)) {
                // SAFETY: Kotlin hands over only whole files `FileChannel.map`
                // mapped read-only, and the array keeps each buffer, and so
                // its mapping, alive for the call.
                unsafe { dont_need(address, len) };
            }
            env.delete_local_ref(buffer).ok()?;
        }
        Some(())
    })
}

/// Has the allocator hand its free pages back to the kernel. Freeing does
/// not: scudo and jemalloc only look for pages to release during later calls
/// into them, so what is freed as the keyboard goes quiet stays resident.
/// Walks the whole allocator under its locks, so never on a thread that is
/// drawing or while a word is being typed. False where there is no way to ask.
#[cfg(target_os = "android")]
pub(crate) fn purge_freed() -> bool {
    use libc::{c_int, c_void};
    // From bionic's malloc.h; `libc` has neither.
    /// From API 28.
    const M_PURGE: c_int = -101;
    /// From API 34: looks everywhere, `M_PURGE` only where it is quick to.
    const M_PURGE_ALL: c_int = -104;
    // Looked up, never linked: bionic has mallopt from API 26 and this
    // library loads from 24, where an undefined symbol would stop it loading.
    // SAFETY: a plain symbol lookup with a literal name. RTLD_DEFAULT is not
    // null on 32-bit bionic, so it has to be libc's.
    let mallopt = unsafe { libc::dlsym(libc::RTLD_DEFAULT, c"mallopt".as_ptr()) };
    if mallopt.is_null() {
        return false;
    }
    // SAFETY: `int mallopt(int, int)`, as malloc.h declares it.
    let mallopt = unsafe { std::mem::transmute::<*mut c_void, extern "C" fn(c_int, c_int) -> c_int>(mallopt) };
    // 1 is done; an option this release does not know answers 0.
    mallopt(M_PURGE_ALL, 0) == 1 || mallopt(M_PURGE, 0) == 1
}

#[cfg(not(target_os = "android"))]
pub(crate) fn purge_freed() -> bool {
    false
}

/// `NativeEngine.nativePurgeFreed()`: [`purge_freed`].
#[no_mangle]
pub extern "system" fn Java_com_wasimaster_wmkeyboard_core_engine_NativeEngine_nativePurgeFreed(mut env: JNIEnv, _class: JClass) {
    guarded(&mut env, (), |_| {
        purge_freed();
        Some(())
    })
}

/// What a mapping has to say in `smaps` before its pages may be dropped, each
/// at 0. `MADV_DONTNEED` on a private mapping also drops the pages the process
/// has written to (a library's relocated tables), and the next read finds the
/// file's own bytes there, which crashes. Those pages are anonymous, but once
/// they are swapped out only `Swap` still counts them: in a keyboard hidden
/// for minutes on a phone with zram that is the usual case, not the rare one.
const CLEAN: [&str; 5] = ["Anonymous:", "Private_Dirty:", "Shared_Dirty:", "Swap:", "Locked:"];

/// A mapping of `smaps` whose lines are being read.
struct Code {
    start: usize,
    end: usize,
    /// Which of [`CLEAN`] it has had, a bit each, all of them 0.
    clean: u8,
    /// One of them was not 0, or did not read as a number.
    kept: bool,
    resident_kb: u64,
}

impl Code {
    /// The mapping a header line of `smaps` opens, if it is one that may be
    /// let go of. A list of what may, never of what may not: private, not
    /// writable, a file still in `dir`, and either code (`r-xp`) or a file
    /// that holds nothing to relocate. So never a read-only segment of a
    /// library, an `.odex` or an `.apk`, which is where relocated tables are.
    fn of(header: &str, dir: &str) -> Option<Code> {
        let mut rest = header;
        let mut field = || {
            let (first, after) = rest.split_once(' ')?;
            rest = after.trim_start();
            Some(first)
        };
        let (start, end) = field()?.split_once('-')?;
        let perms = field()?;
        let (_offset, _device, _inode) = (field()?, field()?, field()?);
        let path = rest.trim_end_matches('\n');
        // The slash keeps a directory whose name starts the same out.
        if !path.strip_prefix(dir)?.starts_with('/') || path.ends_with(" (deleted)") {
            return None;
        }
        let plain = [".vdex", ".dex", ".ttf", ".otf", ".ttc"].iter().any(|kind| path.ends_with(kind));
        if !(perms == "r-xp" || (perms == "r--p" && plain)) {
            return None;
        }
        let (start, end) = (usize::from_str_radix(start, 16).ok()?, usize::from_str_radix(end, 16).ok()?);
        (start < end).then_some(Code { start, end, clean: 0, kept: false, resident_kb: 0 })
    }

    fn line(&mut self, name: &str, line: &str) {
        let kb = line[name.len()..].trim().strip_suffix(" kB").and_then(|n| n.trim_end().parse::<u64>().ok());
        if name == "Rss:" {
            self.resident_kb = kb.unwrap_or(0);
        }
        if let Some(i) = CLEAN.iter().position(|&field| field == name) {
            self.clean |= 1 << i;
            self.kept |= kb != Some(0);
        }
    }

    fn may_go(&self) -> bool {
        !self.kept && self.clean == (1 << CLEAN.len()) - 1
    }
}

/// `go` with each mapping of `smaps` whose pages may be dropped (see
/// [`Code::of`] and [`CLEAN`]), as soon as its last line is read: the reader
/// is then only a few mappings ahead of what the kernel says now.
fn each_code_mapping(mut smaps: impl BufRead, dir: &str, mut go: impl FnMut(&Code)) {
    // Shallower than `/data/app/<package>` it is not one app's own.
    if !dir.starts_with('/') || dir.ends_with('/') || dir.matches('/').count() < 3 {
        return;
    }
    let mut mapping: Option<Code> = None;
    let mut bytes = Vec::new();
    loop {
        bytes.clear();
        // A read that failed leaves the mapping half told, so it stays.
        let Ok(read) = smaps.read_until(b'\n', &mut bytes) else { return };
        // A path that is not text is not ours, and starts another mapping.
        let line = std::str::from_utf8(&bytes).unwrap_or("");
        let name = line.split_whitespace().next().unwrap_or("");
        if name.ends_with(':') && read > 0 {
            if let Some(code) = &mut mapping {
                code.line(name, line);
            }
            continue;
        }
        if let Some(code) = mapping.take().filter(Code::may_go) {
            go(&code);
        }
        if read == 0 {
            return;
        }
        mapping = Code::of(line, dir);
    }
}

/// Lets go of the pages of the app's own code: the files `dir`, where the app
/// is installed, holds that are mapped to run or be read as they are. Only
/// this process maps them, so they count in full as the keyboard's, and the
/// system leaves an input method's alone. Returns the KB they had resident.
pub(crate) fn release_code_pages(dir: &str) -> u64 {
    let Ok(smaps) = std::fs::File::open("/proc/self/smaps") else { return 0 };
    let mut released = 0;
    each_code_mapping(std::io::BufReader::new(smaps), dir, |code| {
        // SAFETY: a private mapping of a file with no page of its own, in
        // memory or in swap, so every page reads back as the file's. The
        // install's files stay mapped for as long as the process lives. A
        // thread running this code meanwhile takes a page fault.
        if unsafe { dont_need(code.start as *mut u8, code.end - code.start) } {
            released += code.resident_kb;
        }
    });
    released
}

/// `NativeEngine.nativeReleaseCodePages(installDir)`: [`release_code_pages`].
#[no_mangle]
pub extern "system" fn Java_com_wasimaster_wmkeyboard_core_engine_NativeEngine_nativeReleaseCodePages(
    mut env: JNIEnv,
    _class: JClass,
    install_dir: JString,
) -> jlong {
    guarded(&mut env, 0, |env| Some(release_code_pages(&read(env, &install_dir)?) as jlong))
}

#[cfg(test)]
mod tests {
    use super::*;
    use std::fs::File;
    use std::path::{Path, PathBuf};
    use std::sync::atomic::{AtomicBool, Ordering};
    use std::sync::{Arc, Mutex, MutexGuard};

    use wm_engine::lm::{Lm, Prefix, Session};
    use wm_engine::punct::Punct;
    use wm_engine::wmdict::{self, Dict, PackedTrie};
    use wm_engine::wmng::{self, NgramPackBuilder, Pack};

    use crate::dict::{DictBytes, DICTS, PACKS};

    /// One at a time: the tests count what is open in the process.
    fn alone() -> MutexGuard<'static, ()> {
        static ONE: Mutex<()> = Mutex::new(());
        ONE.lock().unwrap_or_else(|e| e.into_inner())
    }

    fn map(path: &Path) -> Mmap {
        // SAFETY: nothing writes the file after this.
        unsafe { Mmap::map(&File::open(path).unwrap()) }.unwrap()
    }

    fn file(name: &str, bytes: &[u8]) -> PathBuf {
        let path = std::env::temp_dir().join(format!("wm_engine_pages_{}_{name}", std::process::id()));
        std::fs::write(&path, bytes).unwrap();
        path
    }

    const DIR: &str = "/data/app/~~Ab==/com.example.keys-Cd==";

    /// One mapping as `smaps` tells it, `counts` over its zeros and the
    /// fields in `without` left out.
    fn told(start: usize, perms: &str, path: &str, counts: &[(&str, u64)], without: &str) -> String {
        let mut out = format!("{start:x}-{:x} {perms} 00012000 fe:2d 123456                         {path}\n", start + 0x4000);
        for field in [
            "Size", "KernelPageSize", "MMUPageSize", "Rss", "Pss", "Pss_Dirty", "Shared_Clean", "Shared_Dirty", "Private_Clean",
            "Private_Dirty", "Referenced", "Anonymous", "LazyFree", "AnonHugePages", "ShmemPmdMapped", "FilePmdMapped",
            "Shared_Hugetlb", "Private_Hugetlb", "Swap", "SwapPss", "Locked",
        ] {
            if field != without {
                let kb = counts.iter().find(|(name, _)| *name == field).map_or(0, |(_, kb)| *kb);
                out += &format!("{:<16}{kb:>8} kB\n", format!("{field}:"));
            }
        }
        out + "THPeligible:    0\nVmFlags: rd mr mw me \n"
    }

    fn let_go(smaps: &str, dir: &str) -> Vec<(usize, u64)> {
        let mut out = Vec::new();
        each_code_mapping(smaps.as_bytes(), dir, |code| {
            assert_eq!(0x4000, code.end - code.start);
            out.push((code.start, code.resident_kb));
        });
        out
    }

    #[test]
    fn only_code_and_plain_files_of_the_install_are_let_go_of() {
        let lib = format!("{DIR}/lib/arm64/libwm_engine_jni.so");
        let of = |name: &str| format!("{DIR}/{name}");
        let clean = &[("Rss", 16), ("Private_Clean", 16)][..];
        let go = [
            ("r-xp", lib.clone()),
            ("r-xp", of("base.apk")),
            ("r-xp", of("split_config.arm64_v8a.apk")),
            ("r-xp", of("oat/arm64/base.odex")),
            ("r--p", of("oat/arm64/base.vdex")),
            ("r--p", of("classes.dex")),
            ("r--p", of("a font.ttf")),
        ];
        let stay = [
            // Where relocated tables are, whatever they are counted as.
            ("r--p", lib.clone()),
            ("r--p", of("base.apk")),
            ("r--p", of("oat/arm64/base.odex")),
            ("r--p", of("oat/arm64/base.art")),
            ("rw-p", lib.clone()),
            ("rw-p", of("oat/arm64/base.vdex")),
            ("rwxp", lib.clone()),
            ("r--s", of("oat/arm64/base.vdex")),
            ("---p", lib.clone()),
            ("r-xp", of("base.apk (deleted)")),
            // Another's, or no file at all.
            ("r-xp", "/data/app/~~Ab==/com.example.keys-Cd==2/base.apk".into()),
            ("r-xp", "/apex/com.android.runtime/lib64/bionic/libc.so".into()),
            ("r--p", "/system/fonts/Roboto-Regular.ttf".into()),
            ("r-xp", "/memfd:jit-cache (deleted)".into()),
            ("r--p", "[anon:scudo:primary]".into()),
            ("r--p", String::new()),
        ];
        let mut smaps = String::new();
        for (i, (perms, path)) in go.iter().chain(&stay).enumerate() {
            smaps += &told(0x7000_0000 + i * 0x4000, perms, path, clean, "");
        }
        let expected: Vec<_> = (0..go.len()).map(|i| (0x7000_0000 + i * 0x4000, 16)).collect();
        assert_eq!(expected, let_go(&smaps, DIR));
        // A directory that could be more than the app's own is refused.
        for dir in ["", "/", "/data", "/data/app", "data/app/x/y", &format!("{DIR}/")] {
            assert!(let_go(&smaps, dir).is_empty(), "{dir}");
        }
    }

    #[test]
    fn a_mapping_with_a_page_of_its_own_is_kept() {
        let lib = format!("{DIR}/lib/arm64/libx.so");
        // A library's relocated tables swapped out to zram: nothing in memory,
        // nothing dirty, nothing anonymous. Only `Swap` tells.
        let relro = told(0x7000_0000, "r--p", &lib, &[("Swap", 16), ("SwapPss", 16)], "");
        let same_as_code = told(0x7000_4000, "r-xp", &lib, &[("Swap", 16), ("SwapPss", 16)], "");
        assert!(let_go(&(relro + &same_as_code), DIR).is_empty());

        for field in ["Anonymous", "Private_Dirty", "Shared_Dirty", "Swap", "Locked"] {
            for path in [lib.clone(), format!("{DIR}/oat/arm64/base.vdex")] {
                let perms = if path == lib { "r-xp" } else { "r--p" };
                let next = told(0x7000_4000, perms, &path, &[], "");
                assert!(let_go(&told(0x7000_0000, perms, &path, &[(field, 4)], ""), DIR).is_empty(), "{field}");
                // A kernel that does not say so says nothing, and neither
                // does the mapping after it.
                let silent = told(0x7000_0000, perms, &path, &[], field);
                assert!(let_go(&silent, DIR).is_empty(), "no {field}");
                assert_eq!(vec![(0x7000_4000, 0)], let_go(&(silent + &next), DIR), "no {field}");
                assert_eq!(vec![(0x7000_4000, 0)], let_go(&next, DIR));
            }
        }
    }

    #[test]
    fn a_mapping_told_badly_or_in_part_is_kept() {
        let vdex = format!("{DIR}/oat/arm64/base.vdex");
        let whole = told(0x7000_0000, "r--p", &vdex, &[], "");
        assert_eq!(1, let_go(&whole, DIR).len());
        assert!(let_go(&whole[..whole.find("Locked").unwrap()], DIR).is_empty(), "cut short");
        assert!(let_go(&whole.replacen("Swap:                  0 kB", "Swap:                  ? kB", 1), DIR).is_empty());
        assert!(let_go(&whole.replacen("Swap:                  0 kB", "Swap:                  0 mB", 1), DIR).is_empty());
        assert!(let_go(&whole.replacen("70000000-", "7000000g-", 1), DIR).is_empty());
        assert!(let_go(&whole.replacen("70000000-70004000", "70004000-70004000", 1), DIR).is_empty());
        // A path that is not text ends the mapping before it.
        let mut bytes = told(0x7000_0000, "r--p", &vdex, &[], "Locked").into_bytes();
        bytes.extend_from_slice(b"70004000-70008000 r-xp 00000000 fe:2d 1 \xff\xfe\nLocked: 0 kB\n");
        let mut found = 0;
        each_code_mapping(&bytes[..], DIR, |_| found += 1);
        assert_eq!(0, found);
    }

    /// The kernel's own `smaps`: a clean private mapping lets go of its pages
    /// and reads the same, one with a page written to keeps it.
    #[cfg(any(target_os = "linux", target_os = "android"))]
    #[test]
    fn a_mapped_file_of_the_install_reads_the_same_after_its_pages_go() {
        use memmap2::MmapOptions;
        let _alone = alone();
        let dir = std::env::temp_dir().canonicalize().unwrap().join(format!("wm_engine_code/{}", std::process::id()));
        std::fs::create_dir_all(&dir).unwrap();
        let path = dir.join("base.vdex");
        let bytes: Vec<u8> = (0..300_000u32).map(|i| (i % 251) as u8).collect();
        std::fs::write(&path, &bytes).unwrap();
        let file = File::open(&path).unwrap();
        // SAFETY: nothing writes the file after this.
        let clean = unsafe { MmapOptions::new().map_copy_read_only(&file) }.unwrap();
        // SAFETY: as above.
        let mut written = unsafe { MmapOptions::new().map_copy(&file) }.unwrap();
        written[5_000] = 252;
        let written = written.make_read_only().unwrap();
        assert!(clean[..] == bytes[..] && resident(clean.as_ptr()) > 0);
        assert!(release_code_pages(dir.to_str().unwrap()) > 0);
        assert_eq!(0, resident(clean.as_ptr()));
        assert_eq!(252, written[5_000], "the page written to is the process's own");
        assert!(clean[..] == bytes[..]);
        std::fs::remove_dir_all(dir).unwrap();
    }

    /// Enough words that the list spans several pages of any size.
    fn words() -> Vec<(String, i32)> {
        (0..40_000).map(|i| (format!("w{:x}q{}", i * 7919 % 40_009, i % 13), 1 + i * 31 % 50_000)).collect()
    }

    /// The bytes of the mapping at `address` this process has in memory.
    #[cfg(any(target_os = "linux", target_os = "android"))]
    fn resident(address: *const u8) -> usize {
        let start = format!("{:x}-", address as usize);
        let smaps = std::fs::read_to_string("/proc/self/smaps").unwrap();
        let of_map = smaps.lines().skip_while(|l| !l.starts_with(&start));
        let rss = of_map.into_iter().find(|l| l.starts_with("Rss:")).expect("the mapping's line");
        rss.split_whitespace().nth(1).unwrap().parse::<usize>().unwrap() * 1024
    }

    #[test]
    fn a_released_word_list_and_pack_read_the_same() {
        let _alone = alone();
        let bytes = wmdict::write(&PackedTrie::of(&words()));
        let list = file("list.wmdict", &bytes);
        let mut builder = NgramPackBuilder::new();
        for (i, (word, count)) in words().iter().take(5_000).enumerate() {
            builder.add_bigram(&format!("p{}", i % 97), word, *count);
            builder.add_trigram("one", &format!("p{}", i % 97), word, *count);
        }
        let pack = file("pack.wmng", &wmng::write(&builder.build()));

        let mapped = DICTS.insert(Dict::open(DictBytes::Mapped(map(&list))).unwrap());
        let owned = DICTS.insert(Dict::open(DictBytes::Owned(bytes.clone())).unwrap());
        let grams = PACKS.insert(Pack::open(map(&pack)).unwrap());
        let read = |handle| {
            let dict = DICTS.get(handle).unwrap();
            (dict.entries(), dict.complete_units(&"w1".encode_utf16().collect::<Vec<u16>>(), 50))
        };
        let follow = || {
            let pack = PACKS.get(grams).unwrap();
            (0..97)
                .map(|i| (pack.next_words(&format!("p{i}"), 40), pack.next_words_after("one", &format!("p{i}"), 40)))
                .collect::<Vec<_>>()
        };
        let before = (read(mapped), read(owned), follow());
        assert!(before.2.iter().all(|(two, three)| !two.is_empty() && !three.is_empty()));

        // The copy of a heap trie is not one of them.
        assert_eq!(2, release_pages());
        #[cfg(any(target_os = "linux", target_os = "android"))]
        {
            assert_eq!(0, resident(DICTS.get(mapped).unwrap().bytes().mapped().unwrap().as_ptr()));
            assert_eq!(0, resident(PACKS.get(grams).unwrap().bytes().as_ptr()));
        }
        assert!(DICTS.get(owned).unwrap().bytes().as_ref() == &bytes[..], "the owned copy is as it was");
        assert!(before == (read(mapped), read(owned), follow()));

        DICTS.remove(mapped);
        DICTS.remove(owned);
        PACKS.remove(grams);
        assert_eq!(0, release_pages(), "nothing open, nothing to let go of");
        [list, pack].iter().for_each(|p| std::fs::remove_file(p).unwrap());
    }

    #[test]
    fn a_list_read_and_closed_during_a_release_is_not_disturbed() {
        let _alone = alone();
        let entries = words();
        let list = file("busy.wmdict", &wmdict::write(&PackedTrie::of(&entries)));
        let expected = Dict::open(std::fs::read(&list).unwrap()).unwrap().entries();
        let stop = AtomicBool::new(false);
        std::thread::scope(|scope| {
            for _ in 0..3 {
                scope.spawn(|| {
                    for _ in 0..12 {
                        let handle = DICTS.insert(Dict::open(DictBytes::Mapped(map(&list))).unwrap());
                        let dict = DICTS.get(handle).unwrap();
                        assert!(expected == dict.entries());
                        // Closed while this thread still reads it.
                        DICTS.remove(handle);
                        assert!(expected == dict.entries());
                    }
                    stop.store(true, Ordering::Relaxed);
                });
            }
            while !stop.load(Ordering::Relaxed) {
                release_pages();
            }
        });
        std::fs::remove_file(list).unwrap();
    }

    /// The models are downloads, not test data: `WM_TEST_LM` names a `.wmlm`
    /// and `WM_TEST_PUNCT` a `.wmpt`, and one left out is not checked.
    #[test]
    fn released_models_answer_the_same_to_the_bit() {
        let _alone = alone();
        let bits = |v: &[f32]| v.iter().map(|x| x.to_bits()).collect::<Vec<_>>();
        if let Some(path) = std::env::var_os("WM_TEST_LM") {
            let handle = crate::lm::MODELS.insert(Lm::open(map(Path::new(&path))).unwrap());
            let model = crate::lm::MODELS.get(handle).unwrap();
            let mut kept = Session::new(model.clone());
            let mut let_go = Session::new(model.clone());
            let sentence = ["i", "want", "to", "buy", "a", "new", "phone", "for", "my", "zorblatt"];
            for n in 0..=sentence.len() {
                kept.set_context(Prefix::default(), &sentence[..n]);
                let_go.set_context(Prefix::default(), &sentence[..n]);
                let expected = bits(kept.distribution());
                // Before the distribution, after it, and with the context kept.
                assert_eq!(1, release_pages());
                assert!(expected == bits(let_go.distribution()), "after {n} words");
                assert_eq!(1, release_pages());
                assert_eq!(kept.tokens(), let_go.tokens());
                assert_eq!(
                    kept.logprob("quixotically").map(f32::to_bits),
                    let_go.logprob("quixotically").map(f32::to_bits)
                );
            }
            crate::lm::MODELS.remove(handle);
        }
        if let Some(path) = std::env::var_os("WM_TEST_PUNCT") {
            let handle = crate::punct::MODELS.insert(Punct::open(map(Path::new(&path))).unwrap());
            let model: Arc<_> = crate::punct::MODELS.get(handle).unwrap();
            for sentence in [&["how", "are", "you"][..], &["i", "am", "zorblatt"], &[]] {
                let expected = bits(&model.predict(sentence, Some("en")));
                assert_eq!(1, release_pages());
                assert!(expected == bits(&model.predict(sentence, Some("en"))));
            }
            crate::punct::MODELS.remove(handle);
        }
    }
}
