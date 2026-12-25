//! Backspace over the Brahmic scripts: a whole cluster, consonants joined by
//! the virama with their vowel signs and marks, as one unit. A port of
//! `clusterDeleteLength` in `IndicClusterComposer.kt`. Bengali has its own
//! path, [`crate::bengali_graphemes`].

use std::ops::RangeInclusive;

use icu_properties::props::GeneralCategory;
use icu_properties::CodePointMapData;

/// The block of the script `c` belongs to and the virama that joins its
/// consonants, for every script a cluster is deleted whole in.
pub fn block_of(c: char) -> Option<(RangeInclusive<char>, Option<char>)> {
    Some(match c {
        '\u{900}'..='\u{97F}' => ('\u{900}'..='\u{97F}', Some('\u{94D}')),
        '\u{980}'..='\u{9FF}' => ('\u{980}'..='\u{9FF}', Some('\u{9CD}')),
        '\u{A00}'..='\u{A7F}' => ('\u{A00}'..='\u{A7F}', Some('\u{A4D}')),
        '\u{A80}'..='\u{AFF}' => ('\u{A80}'..='\u{AFF}', Some('\u{ACD}')),
        '\u{B00}'..='\u{B7F}' => ('\u{B00}'..='\u{B7F}', Some('\u{B4D}')),
        '\u{B80}'..='\u{BFF}' => ('\u{B80}'..='\u{BFF}', Some('\u{BCD}')),
        '\u{C00}'..='\u{C7F}' => ('\u{C00}'..='\u{C7F}', Some('\u{C4D}')),
        '\u{C80}'..='\u{CFF}' => ('\u{C80}'..='\u{CFF}', Some('\u{CCD}')),
        '\u{D00}'..='\u{D7F}' => ('\u{D00}'..='\u{D7F}', Some('\u{D4D}')),
        '\u{D80}'..='\u{DFF}' => ('\u{D80}'..='\u{DFF}', Some('\u{DCA}')),
        '\u{1000}'..='\u{109F}' => ('\u{1000}'..='\u{109F}', Some('\u{1039}')),
        '\u{1780}'..='\u{17FF}' => ('\u{1780}'..='\u{17FF}', Some('\u{17D2}')),
        '\u{ABC0}'..='\u{ABFF}' => ('\u{ABC0}'..='\u{ABFF}', Some('\u{ABED}')),
        _ => return None,
    })
}

/// How many UTF-16 units to remove from the end of `text` to delete its last
/// cluster: the trailing marks, their base, then every (virama + base) pair
/// before it. 0 for no text, and one character where `text` does not end in
/// `block`. UTF-16 as [`crate::bengali_graphemes::cluster_delete_length`]
/// counts; within these scripts that is the number of `char`s.
pub fn cluster_delete_length(text: &str, block: RangeInclusive<char>, virama: Option<char>) -> usize {
    let chars: Vec<char> = text.chars().collect();
    let Some(&last) = chars.last() else {
        return 0;
    };
    if !block.contains(&last) {
        return last.len_utf16();
    }
    let categories = CodePointMapData::<GeneralCategory>::new();
    // `left` without the marks it ends in.
    let unmarked = |left: &[char]| {
        let mark = |c: &char| {
            block.contains(c)
                && matches!(
                    categories.get(*c),
                    GeneralCategory::NonspacingMark
                        | GeneralCategory::SpacingMark
                        | GeneralCategory::EnclosingMark
                )
        };
        left.len() - left.iter().rev().take_while(|c| mark(c)).count()
    };
    // The character each step stands on is `chars[end - 1]`, the base.
    let mut end = unmarked(&chars);
    // A virama joins only where an in-script letter comes before it: a stray
    // one must not swallow what precedes it.
    while end >= 3 && Some(chars[end - 2]) == virama && block.contains(&chars[end - 3]) {
        end = unmarked(&chars[..end - 2]);
    }
    let kept = end.saturating_sub(1);
    chars[kept..].iter().map(|c| c.len_utf16()).sum()
}

#[cfg(test)]
mod tests {
    use super::*;

    fn delete(text: &str) -> usize {
        let (block, virama) = block_of(text.chars().last().unwrap_or('क')).unwrap_or(('क'..='क', None));
        cluster_delete_length(text, block, virama)
    }

    #[test]
    fn a_conjunct_goes_whole() {
        assert_eq!(3, delete("क्ष"));
        assert_eq!(2, delete("कि"));
        // Preceded by another syllable: only the last cluster goes.
        assert_eq!(3, delete("नक्ष"));
        assert_eq!(6, delete("स्त्री"));
        assert_eq!(3, delete("ક્ષ"));
        assert_eq!(4, delete("நிக்கு"));
        assert_eq!(2, delete("കാ"));
    }

    #[test]
    fn what_is_no_cluster_goes_one_character_at_a_time() {
        assert_eq!(1, delete("ab"));
        assert_eq!(0, delete(""));
        assert_eq!(2, delete("क😀"));
        assert_eq!(1, delete("कल"));
    }

    #[test]
    fn a_stray_virama_swallows_nothing_before_it() {
        // Marks with no letter under them go together.
        assert_eq!(2, delete("\u{94D}\u{93F}"));
        // The letter after a leading virama goes alone.
        assert_eq!(1, delete("\u{94D}क"));
        assert_eq!(1, delete("a\u{94D}क"));
        assert_eq!(2, delete("क्"));
    }
}
