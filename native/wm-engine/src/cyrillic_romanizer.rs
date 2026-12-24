//! Russian written back in Latin letters, the way "translit" chat spells it:
//! привет is privet, жизнь zhizn, хорошо horosho. A port of
//! `CyrillicRomanizer.kt`.
//!
//! Not a passport or library standard: х is h, щ is sch, the soft and hard
//! signs are dropped, and ы and й are both y. A capital stays a capital
//! (Москва, Moskva), and a word in capitals stays in capitals (ЖКХ, ZHKH).

/// Whole text: every Cyrillic letter becomes Latin, everything else passes
/// through.
pub fn romanize(text: &str) -> String {
    let mut out = String::with_capacity(text.len());
    let mut before: Option<char> = None;
    let mut rest = text.chars().peekable();
    while let Some(c) = rest.next() {
        let small = c.to_lowercase().next().unwrap_or(c);
        match letter(small) {
            None => out.push(c),
            Some(latin) if !c.is_uppercase() || latin.is_empty() => out.push_str(latin),
            Some(latin) => {
                // A word in capitals keeps all of a sound's letters capital.
                let shouting = rest.peek().is_some_and(|n| n.is_uppercase()) || before.is_some_and(char::is_uppercase);
                if shouting {
                    out.push_str(&latin.to_ascii_uppercase());
                } else {
                    out.push_str(&latin[..1].to_ascii_uppercase());
                    out.push_str(&latin[1..]);
                }
            }
        }
        before = Some(c);
    }
    out
}

fn letter(c: char) -> Option<&'static str> {
    Some(match c {
        'а' => "a",
        'б' => "b",
        'в' => "v",
        'г' => "g",
        'д' => "d",
        'е' => "e",
        'ё' => "yo",
        'ж' => "zh",
        'з' => "z",
        'и' => "i",
        'й' => "y",
        'к' => "k",
        'л' => "l",
        'м' => "m",
        'н' => "n",
        'о' => "o",
        'п' => "p",
        'р' => "r",
        'с' => "s",
        'т' => "t",
        'у' => "u",
        'ф' => "f",
        'х' => "h",
        'ц' => "ts",
        'ч' => "ch",
        'ш' => "sh",
        'щ' => "sch",
        'ъ' => "",
        'ы' => "y",
        'ь' => "",
        'э' => "e",
        'ю' => "yu",
        'я' => "ya",
        _ => return None,
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn translit_keeps_capitals() {
        assert_eq!("Privet, kak dela?", romanize("Привет, как дела?"));
        assert_eq!("Moskva ZHKH zhizn schuka", romanize("Москва ЖКХ жизнь щука"));
        assert_eq!("Zhizn Obyom", romanize("Жизнь Объём"));
        assert_eq!("ok 😀", romanize("ok 😀"));
    }
}
