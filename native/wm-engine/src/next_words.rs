//! What the strip offers after a word: how far it reaches, how the user's
//! habits share it with a model, and the English phrases everyone ends the
//! same way. The phone's `NextWordReach`, `NextWordOrder` and
//! `CommonEndings`.

/// How far the strip reaches for the word after the one just written: what
/// is offered on an empty buffer, and how hard those followers press into
/// the strip once the next word's letters start.
#[derive(Clone, Copy, Debug, Default, PartialEq, Eq)]
pub enum NextWordReach {
    /// Nothing predicted after a space; the strip waits for letters.
    Off,
    /// The user's own habits and the context model only.
    Fewer,
    /// Every source, the user's own first.
    #[default]
    Normal,
    /// Every source, and corpus followers carried into typed words too.
    More,
}

impl NextWordReach {
    /// How many followers carry into the strip of a word being typed.
    pub fn carry(self) -> usize {
        match self {
            Self::Off => 0,
            Self::Fewer => 1,
            Self::Normal => 3,
            Self::More => 5,
        }
    }

    /// Whether only the personal sources are read.
    pub fn personal_only(self) -> bool {
        matches!(self, Self::Off | Self::Fewer)
    }

    /// Whether the carry reads the personal sources alone.
    pub fn carry_personal_only(self) -> bool {
        self != Self::More
    }
}

/// A triple typed once is as often chance as habit.
const LEAD_COUNT: i32 = 2;

/// The share of what followed the same two words that a habit needs to lead.
const LEAD_SHARE: f64 = 0.3;

/// The first of `triples`, the words that followed the same two words, best
/// first, when it is a habit strong enough to go before a model's words.
/// `count` is how often each one was typed there.
pub(crate) fn lead(triples: &[String], count: impl Fn(&str) -> i32) -> Option<&String> {
    let first = triples.first()?;
    let typed = count(first);
    let total: i64 = triples.iter().map(|w| i64::from(count(w))).sum();
    (typed >= LEAD_COUNT && f64::from(typed) >= LEAD_SHARE * total as f64).then_some(first)
}

/// `lead` first, then `model` and `habits` in turn, the model's word before
/// the user's, so neither side shuts the other out. With nothing from a
/// model this is `habits` as they were, since `lead` is their first.
pub(crate) fn blend(lead: Option<&String>, habits: Vec<String>, model: &[String]) -> Vec<String> {
    let mut out: Vec<String> = lead.cloned().into_iter().collect();
    let (mut own, mut read) = (habits.into_iter(), model.iter().cloned());
    fn next(from: &mut dyn Iterator<Item = String>, out: &mut Vec<String>) -> bool {
        for word in from {
            if !out.contains(&word) {
                out.push(word);
                return true;
            }
        }
        false
    }
    loop {
        let from_model = next(&mut read, &mut out);
        let from_habits = next(&mut own, &mut out);
        if !from_model && !from_habits {
            return out;
        }
    }
}

/// A context model's word at least this likely (ln 0.5) means the model is
/// sure enough to keep its own order.
pub(crate) const SURE: f32 = -std::f32::consts::LN_2;

/// The words before, lower case and space-joined, to what ends them, best
/// first. English phrases nearly everyone ends the same way; the next-word
/// models rank some of these low.
const ENDINGS: &[(&str, &[&str])] = &[
    ("love you", &["too"]),
    ("thank you", &["so", "very"]),
    ("thank you so", &["much"]),
    ("thank you very", &["much"]),
    ("thanks so", &["much"]),
    ("how are", &["you"]),
    ("see you", &["soon", "later"]),
    ("nice to meet", &["you"]),
    ("looking forward", &["to"]),
    ("as soon as", &["possible"]),
    ("in order", &["to"]),
    ("in front", &["of"]),
    ("on the other", &["hand"]),
    ("at the same", &["time"]),
    ("happy new", &["year"]),
    ("first of", &["all"]),
    ("once upon a", &["time"]),
    ("have a nice", &["day"]),
];

/// What ends the phrase the last three words make, or else the last two.
/// The words come in lower case, last one in `previous`.
pub fn common_endings(previous3: Option<&str>, previous2: Option<&str>, previous: &str) -> &'static [&'static str] {
    let Some(two) = previous2 else { return &[] };
    let of = |phrase: &str| ENDINGS.iter().find(|(p, _)| *p == phrase).map(|(_, e)| *e);
    previous3
        .and_then(|three| of(&format!("{three} {two} {previous}")))
        .or_else(|| of(&format!("{two} {previous}")))
        .unwrap_or(&[])
}

/// `ordered` with `endings` in front, behind `lead` when there is one.
pub(crate) fn endings_ahead(ordered: Vec<String>, lead: Option<&String>, endings: &[&str]) -> Vec<String> {
    if endings.is_empty() {
        return ordered;
    }
    let mut out: Vec<String> = lead.cloned().into_iter().collect();
    for word in endings.iter().map(|w| w.to_string()).chain(ordered) {
        if !out.contains(&word) {
            out.push(word);
        }
    }
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    fn words(list: &[&str]) -> Vec<String> {
        list.iter().map(|w| w.to_string()).collect()
    }

    #[test]
    fn every_level_carries_what_its_name_says() {
        assert_eq!(0, NextWordReach::Off.carry());
        assert!(NextWordReach::Fewer.carry() < NextWordReach::Normal.carry());
        assert!(NextWordReach::Normal.carry() < NextWordReach::More.carry());
        assert!(NextWordReach::Fewer.personal_only() && !NextWordReach::Normal.personal_only());
        assert!(NextWordReach::Normal.carry_personal_only() && !NextWordReach::More.carry_personal_only());
    }

    #[test]
    fn a_habit_leads_only_when_strong() {
        let triples = words(&["record", "table", "chair"]);
        let counted = |a: i32, b: i32| {
            let triples = triples.clone();
            lead(&triples, |w| if w == "record" { a } else { b }).cloned()
        };
        assert_eq!(None, counted(1, 0));
        assert_eq!(Some("record".into()), counted(2, 0));
        assert_eq!(Some("record".into()), counted(3, 3));
        assert_eq!(None, counted(2, 3), "a quarter of what followed");
        assert_eq!(None, lead(&[], |_| 9));
    }

    #[test]
    fn the_model_and_the_habits_take_turns() {
        let blended = |lead: Option<&str>, habits: &[&str], model: &[&str]| {
            blend(lead.map(str::to_string).as_ref(), words(habits), &words(model))
        };
        assert_eq!(["light", "keyboard", "radio", "table"], blended(None, &["keyboard", "table"], &["light", "radio"])[..]);
        assert_eq!(["keyboard", "light", "table"], blended(Some("keyboard"), &["keyboard", "table"], &["light"])[..]);
        assert_eq!(["a", "b"], blended(Some("a"), &["a", "b"], &[])[..]);
        assert_eq!(["a", "b", "c"], blended(None, &["b", "c"], &["a", "b", "c"])[..]);
    }

    #[test]
    fn phrases_end_as_everyone_ends_them() {
        assert_eq!(["too"], common_endings(Some("i"), Some("love"), "you"));
        assert_eq!(["much"], common_endings(Some("thank"), Some("you"), "so"));
        assert_eq!(["time"], common_endings(Some("once"), Some("upon"), "a"));
        assert!(common_endings(None, None, "you").is_empty());
        assert!(common_endings(None, Some("by"), "the").is_empty());
        assert_eq!(["too", "a"], endings_ahead(words(&["a", "too"]), None, &["too"])[..]);
        assert_eq!(["b", "too", "a"], endings_ahead(words(&["b", "a"]), Some(&"b".to_string()), &["too"])[..]);
    }
}
