//! Tells a long word no list holds from several words typed without their
//! spaces, when a reading has put spaces into it.
//!
//! Spanish, French, Italian and Portuguese build long words by ending
//! (*desproporcionalmente*, *incontestabilissimo*), and a list never has them
//! all. Read as listed words only, such a word comes out as the two or three
//! short ones it happens to contain. A run of letters that long is far
//! oftener one word than three, so a space needs a reason: the two words
//! beside it are a pair that has been seen, or a tap low on its key was aimed
//! at the space bar. A port of `BrokenWords.kt`.

/// Languages whose long words are mostly one word with endings on it.
pub const LANGUAGES: [&str; 4] = ["es", "fr", "it", "pt"];

/// Shorter than this the reading's own margin decides: `apartir` is *a
/// partir*.
pub const MIN_LENGTH: usize = 10;

/// Whether `reading` breaks `typed` up at a place with nothing to vouch for
/// it. `known_pair` says whether two words have been seen together, and
/// `bar_tap` whether the letter at a place in `typed`, counted in characters,
/// was typed low enough on its key to have been meant for the space bar. For
/// the languages of [`LANGUAGES`]; the caller asks.
pub fn is_broken(
    typed: &str,
    reading: &str,
    known_pair: &dyn Fn(&str, &str) -> bool,
    bar_tap: &dyn Fn(usize) -> bool,
) -> bool {
    let length = typed.chars().count();
    if length < MIN_LENGTH {
        return false;
    }
    let words: Vec<&str> = reading.split(' ').filter(|w| !w.is_empty()).collect();
    let mut letters = 0;
    words.windows(2).enumerate().any(|(i, pair)| {
        letters += pair[0].chars().count();
        // Where the space's letter can be: after `letters` letters, one
        // further for each earlier space that stood on a letter of its own,
        // and one either way for a letter dropped or doubled.
        !known_pair(pair[0], pair[1]) && !(letters - 1..=letters + i + 1).any(|at| at < length && bar_tap(at))
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    fn broken(typed: &str, reading: &str, bar_tap: Option<char>) -> bool {
        let pair = |a: &str, b: &str| [("muito", "obrigado"), ("por", "favor")].contains(&(a, b));
        let at = bar_tap.map(|c| typed.chars().position(|t| t == c).unwrap());
        is_broken(typed, reading, &pair, &|i| Some(i) == at)
    }

    #[test]
    fn a_long_word_is_not_its_pieces() {
        assert!(broken("desproporcionalmente", "des proporcional mente", None));
        assert!(broken("incontestavelmente", "incontestável mente", None));
        // One pair seen does not vouch for the next.
        assert!(broken("muitoobrigadomente", "muito obrigado mente", None));
    }

    #[test]
    fn words_seen_together_are_separated() {
        assert!(!broken("muitoobrigado", "muito obrigado", None));
    }

    #[test]
    fn a_tap_aimed_at_the_bar_is_a_space() {
        assert!(!broken("estavabchegando", "estava chegando", Some('b')));
        assert!(broken("estavabchegando", "estava chegando", None));
    }

    #[test]
    fn short_runs_are_left_to_the_reading() {
        assert!(!broken("apartir", "a partir", None));
        assert!(!broken("desproporcionalmente", "desproporcionalmente", None));
        assert!(!broken("desproporcionalmente", "", None));
    }
}
