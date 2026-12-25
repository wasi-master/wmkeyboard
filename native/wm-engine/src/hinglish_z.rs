//! Hinglish words with a z that somebody, or a speech recognizer, wrote with a
//! j: "jindagi", "jarurat", "kamjor". The Kotlin `HinglishZ`;
//! [`hindi_nukta`](crate::hindi_nukta) mends the same words in Devanagari.
//!
//! Only listed spellings change, each to the one Hinglish chat writes. Which
//! words have a z cannot be told from their letters (jaana, jaldi and jeena
//! keep their j), and words that are also a common name or another word with a
//! j (raj, tej, jor, gujar) are left out.

use std::borrow::Cow;
use std::collections::HashMap;
use std::sync::OnceLock;

/// The z spelling, then the j ones as recognizers and people write them.
const SPELLINGS: &str = "\
zindagi: jindagi jindgi jindagee jindgee\n\
zindagiyan: jindagiyan jindgiyan\n\
zinda: jinda\n\
zindadil: jindadil\n\
zaroor: jaroor jarur jaruur\n\
zaroorat: jaroorat jarurat jaroorath\n\
zarooratein: jarooraten jaruraten\n\
zaroori: jaroori jaruri\n\
zyada: jyada jyaada jayada\n\
zariye: jariye jariyee\n\
zariya: jariya\n\
zameen: jameen jamin jamiin\n\
zamana: jamana jamaana\n\
zamane: jamane jamaane\n\
zamanat: jamanat jamaanat\n\
zabardast: jabardast jabardust jabarjast\n\
zabaan: jabaan jaban\n\
zubaan: jubaan juban\n\
zimmedaar: jimmedar jimmedaar jimmewar jimmewaar\n\
zimmedaari: jimmedari jimmedaari jimmewari jimmewaari\n\
zikr: jikr jikar\n\
zahir: jahir jaahir\n\
zalim: jalim jaalim\n\
zulm: julm\n\
zahar: jahar jehar\n\
zakhm: jakhm jakham\n\
zakhmi: jakhmi\n\
zukam: jukam jukaam\n\
zevar: jevar jewar\n\
zanjeer: janjeer janjir\n\
zidd: jidd\n\
zid: jid\n\
kamzor: kamjor kamjoor\n\
kamzori: kamjori kamjoori\n\
mazboot: majboot majbut majbuut\n\
mazbooti: majbooti majbuti\n\
mazdoor: majdoor majdur\n\
mazhab: majhab\n\
mazaak: majak majaak\n\
mazedaar: majedar majedaar\n\
maza: maja\n\
nazar: najar\n\
nazdeek: najdeek najdik\n\
manzil: manjil\n\
manzoor: manjoor manjur\n\
marzi: marji\n\
mareez: marij mareej\n\
hazaar: hajaar\n\
hazir: hajir haajir\n\
hazam: hajam\n\
awaaz: awaj awaaj aawaj aawaaj aavaj\n\
azaad: ajad ajaad aajad aajaad\n\
azaadi: ajadi ajaadi aajadi aajaadi\n\
andaaz: andaj andaaj\n\
andaaza: andaja andaaja\n\
intezaar: intjar intjaar intejar intejaar intajar\n\
intezaam: intjam intjaam intejam intejaam\n\
izzat: ijjat\n\
ijazat: ijajat\n\
izhaar: ijhar ijhaar\n\
izafa: ijafa ijaafa\n\
bazaar: bajar bajaar\n\
kagaz: kagaj kaagaj\n\
karz: karj\n\
karza: karja\n\
farz: farj\n\
rozgar: rojgar rojgaar\n\
rozana: rojana rojaana\n\
naraaz: naraj naraaj\n\
naraazgi: narajgi naraajgi\n\
gazab: gajab\n\
ghazal: gajal\n\
wazan: wajan vajan\n\
wazir: wajir vajir\n\
sabzi: sabji\n\
sabziyan: sabjiyan\n\
taaza: taja taaja\n\
taazgi: tajgi taajgi\n\
nazuk: najuk naajuk\n\
saazish: sajish saajish\n\
jahaaz: jahaj jahaaj\n\
auzaar: aujar aujaar\n\
pyaaz: pyaj pyaaj\n\
hargiz: hargij\n\
kameez: kamij kameej\n\
darzi: darji\n\
buzurg: bujurg\n\
lafz: lafj\n\
alfaaz: alfaj alfaaj\n\
hifazat: hifajat hifaajat\n\
lazmi: lajmi laajmi\n\
mizaaj: mijaj mijaaj\n\
angrez: angrej\n\
angrezi: angreji\n\
darwaza: darwaja darwaaja darvaja\n\
dastavez: dastavej\n\
tameez: tamij tameej\n\
badtameez: badtamij badtameej\n\
mezbaan: mejban mejbaan\n\
khazana: khajana khajaana\n\
razai: rajai rajaai\n\
azeez: ajeej ajij\n\
namaz: namaj namaaj\n\
parhez: parhej\n\
lihaaz: lihaj lihaaj\n\
etraaz: etraj etraaj aitraj aitraaj\n\
tarazu: taraju taraaju\n\
mahaz: mahaj\n\
muaavza: muavja muaavja muavaja\n\
shehzada: shahjada shehjada shahjaada shehjaada\n\
shehzadi: shahjadi shehjadi shahjaadi shehjaadi\n\
nazla: najla\n\
nazara: najara najaara\n\
jazbaat: jajbaat jajbat jajbaath\n\
jazbaati: jajbaati jajbati\n\
zabardasti: jabardasti jabarjasti\n\
mazdoori: majdoori majduri\n\
roz: roj\n\
ziddi: jiddi\n\
guzarish: gujarish gujaarish\n\
nazariya: najariya najaria\n\
zahreela: jahreela jahrila jehrila\n\
zaayka: jayka jaayka jaika\n\
zara: jara jaraa\n\
zindabad: jindabad jindabaad\n\
fizool: fijool fijul\n\
hazaron: hajaron hajaaron";

fn listed() -> &'static HashMap<&'static str, &'static str> {
    static TABLE: OnceLock<HashMap<&str, &str>> = OnceLock::new();
    TABLE.get_or_init(|| {
        let rows = SPELLINGS.lines().filter_map(|row| row.split_once(':'));
        rows.flat_map(|(z, js)| js.split_whitespace().map(move |j| (j, z))).collect()
    })
}

/// A small-letter word with its z read as j and its long vowels as short, the
/// ways a heard spelling drifts from the user's: "jazbaat", "jajbaat" and
/// "jajbat" are all "jajbat".
fn fold(word: &str) -> String {
    word.replace('z', "j").replace("aa", "a").replace("ee", "i").replace("ii", "i").replace("oo", "u").replace("uu", "u")
}

/// `text` with every listed j spelling replaced, its capitals kept.
///
/// `own` are the user's own words: one with a z also stands for the j
/// spellings it would come back in, so "Jazbaat" turns a heard "jajbat" into
/// "jazbaat". Words of it without a z do nothing.
pub fn respell<'a>(text: &'a str, own: &[&str]) -> Cow<'a, str> {
    if !text.contains(['j', 'J']) {
        return Cow::Borrowed(text);
    }
    let own = own.iter().map(|word| word.trim().to_lowercase());
    let own: HashMap<String, String> = own
        .filter(|word| word.contains('z') && word.bytes().all(|c| c.is_ascii_lowercase()))
        .map(|word| (fold(&word), word))
        .collect();
    let mut out = String::with_capacity(text.len() + 8);
    let mut rest = text;
    while !rest.is_empty() {
        let end = rest.find(|c: char| !c.is_ascii_alphabetic()).unwrap_or(rest.len());
        let word = &rest[..end];
        match fixed(word, &own) {
            Some(fixed) => out.push_str(&fixed),
            None => out.push_str(word),
        }
        rest = &rest[end..];
        let gap = rest.find(|c: char| c.is_ascii_alphabetic()).unwrap_or(rest.len());
        out.push_str(&rest[..gap]);
        rest = &rest[gap..];
    }
    Cow::Owned(out)
}

fn fixed(word: &str, own: &HashMap<String, String>) -> Option<String> {
    let lower = word.to_ascii_lowercase();
    if !lower.contains('j') {
        return None;
    }
    let fixed = listed().get(lower.as_str()).copied().or_else(|| own.get(&fold(&lower)).map(String::as_str))?;
    let first = word.starts_with(|c: char| c.is_ascii_uppercase());
    Some(match first {
        true if word.len() > 1 && word.bytes().all(|c| c.is_ascii_uppercase()) => fixed.to_ascii_uppercase(),
        true => fixed[..1].to_ascii_uppercase() + &fixed[1..],
        false => fixed.to_string(),
    })
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn a_j_spelling_gets_its_z_and_keeps_its_capitals() {
        assert_eq!("Zindagi zaroorat, Kamzor", respell("Jindagi jarurat, Kamjor", &[]));
        assert_eq!("ZABARDAST zahir izhaar", respell("JABARDAST jahir ijhaar", &[]));
        assert_eq!("Jazbaat zyada", respell("Jajbaat jyada", &[]));
        // Words said with a j keep it, and so does a word inside another.
        for text in ["jaana jaldi baji majboor", "Jindagiyaan", "no such letter", "ज j", ""] {
            assert_eq!(text, respell(text, &[]));
        }
    }

    #[test]
    fn a_word_of_the_users_own_mends_its_j_spellings() {
        let own = ["Jazbaat", " Zoya ", "kal", "zé"];
        assert_eq!("Jazbaat aur jazbaat", respell("Jajbaat aur jajbat", &own));
        assert_eq!("zoya", respell("joya", &own));
        assert_eq!("jal", respell("jal", &own));
    }

    #[test]
    fn every_listed_spelling_is_small_letters() {
        assert_eq!(254, listed().len());
        assert!(listed().iter().all(|(j, z)| j.bytes().chain(z.bytes()).all(|c| c.is_ascii_lowercase()) && j.contains('j')));
    }
}
