//! Character-level reranking of the Pinyin decoder's full-input candidates.

use std::fs::File;
use std::sync::{Arc, LazyLock};

use chinese_ime_lm::{CandidateFacts, Reranker, SentenceModel};
use jni::objects::{JClass, JString};
use jni::sys::{jint, jlong};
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
pub extern "system" fn Java_com_wasimaster_wmkeyboard_core_input_composer_CjkNative_pinyinModelBest(
    mut env: JNIEnv,
    _class: JClass,
    handle: jlong,
    context: JString,
    candidates: JString,
) -> jint {
    guarded(&mut env, -1, |env| {
        let model: Arc<SentenceModel> = MODELS.get(handle)?;
        let context = read(env, &context)?;
        let candidates = read(env, &candidates)?;
        let texts: Vec<_> = candidates.split('\u{1}').collect();
        let mut reranker = Reranker::new(model);
        // Kotlin has already kept full readings and checked the dictionary leader.
        reranker
            .best_where(&context, &texts, |_| CandidateFacts {
                answers_key: true,
                trusted_dictionary_hit: false,
            })
            .map(|index| index as jint)
    })
}
