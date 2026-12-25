//! The dot (nukta) everyday Hindi leaves out: the Kotlin `HindiNukta`. Hindi
//! writes the z of *zindagi* as ज़ and the f of *saaf* as फ़, but most people
//! write the plain letters, जिंदगी and साफ, which read letter by letter as
//! "jindagi" and "saaph". Nobody types those in Hinglish.
//!
//! Which words have a z cannot be told from their letters, so those are listed
//! by stem. For फ it is the other way round: nearly every word with it is
//! Persian, Arabic or English and said with an f, and the native words said
//! with ph are the ones listed.

use std::collections::HashMap;
use std::sync::OnceLock;

use crate::devanagari_romanizer::{is_devanagari, normalize};

const NUKTA: char = '\u{93c}';
const VIRAMA: char = '\u{94d}';
const JA: char = 'ज';
const PHA: char = 'फ';

/// Word beginnings with a z, written with the dot; whatever follows is kept,
/// so ज़रूर covers ज़रूरत and ज़रूरी.
const STEMS: &str = "\
    ज़िंदगी ज़िन्दगी ज़िंदा ज़िन्दा ज़िंदादिल ज़रूर ज़रुर ज़्यादा ज़रिए ज़रिये ज़रिया ज़मीन ज़माना \
    ज़माने ज़मानत ज़बरदस्त ज़बर्दस्त ज़बरन ज़बान ज़ुबान ज़िम्मेदार ज़िम्मेवार ज़िम्मा ज़िम्मे ज़िक्र \
    ज़ाहिर ज़ालिम ज़ुल्म ज़हर ज़ख्म ज़ख्मी ज़ुकाम ज़ेवर ज़ंजीर ज़ोर ज़ोरदार ज़ब्त ज़िद ज़िद्द ज़ीरो ज़ूम \
    ज़ैतून ज़ेहन ज़ायका ज़मीर ज़नाना चीज़ नज़र नज़रअंदाज़ नज़ारा नज़ारे नज़दीक नज़ाकत मज़ा मज़े मज़ेदार \
    मज़ाक मज़बूत मज़दूर मज़हब मज़मून मंज़िल मंज़ूर मर्ज़ी मरीज़ मर्ज़ हज़ार हज़म हाज़िर हाज़िरी आवाज़ \
    आज़ाद आज़मा अंदाज़ अन्दाज़ अंदाज़ा इंतज़ार इन्तज़ार इंतज़ाम इन्तज़ाम इजाज़त इज़्ज़त इज़हार इज़ाफा \
    तेज़ तेज़ी दरवाज़ दस्तावेज़ बाज़ार बाज़ी बाज़ू बदतमीज़ तमीज़ कमज़ोर कागज़ कब्ज़ कर्ज़ फर्ज़ फर्ज़ी \
    रोज़ रोज़ा रोज़गार रोज़ाना नाराज़ गुज़र गुज़ार गज़ब गज़ल वज़न वज़ीर वज़ीफा मेज़ मेज़बान मिज़ाज \
    अंग्रेज़ अंग्रेज़ी खज़ान साज़िश राज़ी रज़ामंद रज़ाई नाज़ुक ताज़ा ताज़ी ताज़े ताज़गी सब्ज़ी अज़ीज़ \
    अज़ान नमाज़ परहेज़ लिहाज़ एतराज़ ऐतराज़ तराज़ू जहाज़ औज़ार प्याज़ हरगिज़ महज़ मुआवज़ा मोज़ा मोज़े \
    कमीज़ दर्ज़ी बुज़ुर्ग बुज़दिल धोखेबाज़ बल्लेबाज़ गेंदबाज़ आतिशबाज़ शहज़ादा शहज़ादी अल्फाज़ लफ्ज़ \
    हिफाज़त लाज़मी लाज़िम नज़ला प्लीज़ साइज़ प्राइज़ सरप्राइज़ क्विज़ मैगज़ीन म्यूज़ियम म्यूज़िक डिज़ाइन \
    डिज़ाइनर बिज़नेस बिज़ी न्यूज़ यूज़र ब्राउज़र रिज़ल्ट रिलीज़ एग्ज़ाम सीज़न कज़िन पिज़्ज़ा टीज़र \
    फ्रीज़र लेज़र ट्रेज़र";

/// Short words that are only the whole word: सज़ा is a punishment, सजाना is to
/// decorate.
const EXACT: &str = "\
    ज़ोन सज़ा सज़ाएं सज़ाएँ सज़ाओं ज़रा ज़िप ज़ू फ्रिज़ फ़्रीज़ फ्रीज़ ईज़ी क्रेज़ी";

/// What a stem would catch and should not: गुजरात is no गुज़र.
const NOT_Z: [&str; 10] = [
    "गुजरात", "गुजराल", "तेजस", "तेजपाल", "मेजर", "मजाल", "रोजर", "जोरहाट", "बाजीराव", "राजीव",
];

/// Native words said with ph: फिर, फल, फूल.
const PH: [&str; 33] = [
    "फिर", "फल", "फूल", "फुला", "फूट", "फूंक", "फूँक", "फुंक", "फेंक", "फेर", "फैल", "फट", "फाट",
    "फाड़", "फंस", "फँस", "फांस", "फाँस", "फिसल", "फोड़", "फुसफुस", "फीका", "फीकी", "फीके", "फड़",
    "फेफड़", "फाल्गुन", "फुदक", "फुहार", "फावड़", "फंद", "फन्द", "गुफा",
];

/// The same, inside a longer word: सफल, विफलता, मूंगफली.
const PH_INSIDE: [&str; 6] = ["सफल", "विफल", "निष्फल", "मूंगफली", "मूँगफली", "फलस्वरूप"];

/// `words` by their spelling without the dots.
fn by_plain(words: &'static str) -> HashMap<String, &'static str> {
    words.split_whitespace().map(|word| (word.replace(NUKTA, ""), word)).collect()
}

/// `word`, its nukta letters taken apart, with its missing dots, or as it is.
/// A letter the writer dots elsewhere in the word is meant where it is bare.
pub fn restored(word: &str) -> String {
    let word = with_z(word).unwrap_or_else(|| word.to_string());
    with_f(&word).unwrap_or(word)
}

/// Every Devanagari word of `text` through [`restored`], ready for the
/// romanizer: जिंदगी then reads as zindagi.
pub fn restored_text(text: &str) -> String {
    let text = normalize(text);
    let mut out = String::with_capacity(text.len() + 8);
    let mut rest = text.as_str();
    while !rest.is_empty() {
        let word = rest.find(|c| !is_devanagari(c)).unwrap_or(rest.len());
        out.push_str(&restored(&rest[..word]));
        rest = &rest[word..];
        let gap = rest.find(is_devanagari).unwrap_or(rest.len());
        out.push_str(&rest[..gap]);
        rest = &rest[gap..];
    }
    out
}

fn with_z(word: &str) -> Option<String> {
    static TABLES: OnceLock<[HashMap<String, &str>; 2]> = OnceLock::new();
    if !word.contains(JA) || dotted(word, JA) {
        return None;
    }
    let [exact, stems] = TABLES.get_or_init(|| [by_plain(EXACT), by_plain(STEMS)]);
    if let Some(whole) = exact.get(word) {
        return Some(whole.to_string());
    }
    // The longest stem first; one letter is none.
    let ends = word.char_indices().map(|(at, c)| at + c.len_utf8()).skip(1);
    let (whole, end) = ends.collect::<Vec<_>>().into_iter().rev().find_map(|end| Some((stems.get(&word[..end])?, end)))?;
    (!NOT_Z.iter().any(|w| word.starts_with(w))).then(|| format!("{whole}{}", &word[end..]))
}

fn with_f(word: &str) -> Option<String> {
    if !word.contains(PHA)
        || dotted(word, PHA)
        || PH.iter().any(|w| word.starts_with(w))
        || PH_INSIDE.iter().any(|w| word.contains(w))
    {
        return None;
    }
    let mut out = String::with_capacity(word.len() + 2);
    for (at, c) in word.char_indices() {
        out.push(c);
        // स्फ is Sanskrit's sph: विस्फोट, स्फूर्ति.
        if c == PHA && !word[..at].ends_with(&format!("स{VIRAMA}")) {
            out.push(NUKTA);
        }
    }
    Some(out)
}

fn dotted(word: &str, letter: char) -> bool {
    word.match_indices(letter).any(|(at, bare)| word[at + bare.len()..].starts_with(NUKTA))
}

#[cfg(test)]
mod tests {
    use super::*;
    use crate::devanagari_romanizer::romanize;

    #[test]
    fn a_native_j_or_ph_keeps_its_letter() {
        for word in ["जाना", "जीवन", "गुजरात", "राजीव", "मेजर", "मजबूर", "फिर", "सफल", "विस्फोट", "ज़रूर", "काम", ""] {
            assert_eq!(word, restored(word));
        }
    }

    #[test]
    fn a_missing_dot_comes_back() {
        for (bare, whole) in [
            ("मजेदार", "मज़ेदार"), ("फर्ज", "फ़र्ज़"), ("सजा", "सज़ा"), ("सजाना", "सजाना"), ("जिंदगी", "ज़िंदगी"), ("जरूरत", "ज़रूरत"),
            ("साफ", "साफ़"), ("फोन", "फ़ोन"),
        ] {
            assert_eq!(whole, restored(bare));
        }
        assert_eq!("ज़रूर, साफ़ abc जाना!", restored_text("जरूर, साफ abc जाना!"));
        assert_eq!("zindagi", romanize(&restored_text("जिंदगी")));
        assert_eq!("", restored_text(""));
    }
}
