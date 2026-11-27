//! Character-level reranking of the Pinyin decoder's full-input candidates.

use std::fs::File;
use std::ptr::null_mut;
use std::sync::LazyLock;

use chinese_ime_lm::SentenceModel;
use jni::objects::{JClass, JString};
use jni::sys::{jfloatArray, jlong};
use jni::JNIEnv;
use memmap2::Mmap;

use crate::guard::{guarded, read};
use crate::handles::Registry;

static MODELS: LazyLock<Registry<SentenceModel>> = LazyLock::new(Registry::new);

#[no_mangle]
pub extern "system" fn Java_com_wasimaster_wmkeyboard_core_input_composer_CjkNative_pinyinModelOpen(
    mut env: JNIEnv,
    _class: JClass,
    path: JString,
) -> jlong {
    guarded(&mut env, 0, |env| {
        const MAX_BYTES: u64 = 26_000_000;
        let path = read(env, &path)?;
        let file = File::open(path).ok()?;
        if file.metadata().ok()?.len() > MAX_BYTES {
            return None;
        }
        // SAFETY: the downloader replaces installed weights by rename.
        let bytes = unsafe { Mmap::map(&file) }.ok()?;
        Some(MODELS.insert(SentenceModel::load(&bytes).ok()?))
    })
}

#[no_mangle]
pub extern "system" fn Java_com_wasimaster_wmkeyboard_core_input_composer_CjkNative_pinyinModelClose(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
) {
    guarded(&mut env, (), |_| {
        MODELS.remove(handle);
        Some(())
    })
}

#[no_mangle]
pub extern "system" fn Java_com_wasimaster_wmkeyboard_core_input_composer_CjkNative_pinyinModelScores(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    context: JString,
    candidates: JString,
) -> jfloatArray {
    guarded(&mut env, null_mut(), |env| {
        let model = MODELS.get(handle)?;
        let context = read(env, &context)?;
        let candidates = read(env, &candidates)?;
        let texts: Vec<_> = candidates.split('\u{1}').collect();
        let scores = model.score(&context, &texts);
        let out = env.new_float_array(scores.len() as i32).ok()?;
        env.set_float_array_region(&out, 0, &scores).ok()?;
        Some(out.into_raw())
    })
}
