//! What the engine gives back while the keyboard is hidden, in three calls
//! `NativeEngine` makes at different times:
//!
//! - `trimIdle`: what the decoders keep for the next keystroke. The glide
//!   decoders keep the workspace their longest stroke grew (a column of
//!   samples per state, about 5 MB after a long one) and the tap decoder
//!   keeps the last buffer's search (over a megabyte after a long word).
//!   Both are rebuilt by the next stroke or keystroke, which reads what it
//!   would have read with them kept.
//! - `releasePages`: the pages of the mapped files. One word typed reads the
//!   whole context model (10.5 MB for English), and the word lists and the
//!   n-gram pack are read whole within a few hundred words.
//! - `purgeFreed`: the free pages the allocator keeps to itself.

use jni::objects::{JByteBuffer, JClass, JObjectArray};
use jni::JNIEnv;
use memmap2::Mmap;

use crate::guard::guarded;

/// Trims every thread's glide lane and the tap decoder's session. A lane or
/// the session in use at the time is trimmed by the call using it once it is
/// done. Returns the lanes trimmed now and whether the session was.
pub(crate) fn trim_idle() -> (usize, bool) {
    (crate::glide::trim_lanes(), crate::decoder::trim_session())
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
/// mapping starts. On anonymous memory (a heap block) the same call would
/// throw the contents away and read back zeros.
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
