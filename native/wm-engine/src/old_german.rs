//! German spellings the 1996 reform replaced: *daß* is *dass* now, *muß* is
//! *muss*. German word lists counted from old text hold them, so the
//! predictor never offers one, and never respells one that was typed. A port
//! of `OldGermanSpellings.kt`, whose notes say what is left out and why:
//! what is still right somewhere (*Geschoß*), what is also another word
//! (*Schoß*) or a name (*Haß*, *Schloß*), and what was never right.
//!
//! Swiss German writes no `ß` at all, so it has none of these.

use std::collections::HashSet;
use std::sync::OnceLock;

/// The language these are spellings of.
pub const LANGUAGE: &str = "de";

/// Whether `key`, in lower case, is one of them.
pub fn contains(key: &str) -> bool {
    static SET: OnceLock<HashSet<&str>> = OnceLock::new();
    key.contains('ß') && SET.get_or_init(|| WORDS.split_whitespace().collect()).contains(key)
}

/// Every one of them, sorted as the phone's list is.
pub(crate) const WORDS: &str = "\
abfluß abflußrinne abflußrohr abriß abschiedskuß abschluß abschlußarbeit abschlußball abschlußbericht
abschlußexamen abschlußfeier abschlußjahr abschlußklasse abschlußprüfung abschoß abschuß abszeß aderlaß
adreßbuch alkoholeinfluß amboß amtsmißbrauch anfaßt anfaßte angefaßt angepaßt anlaß anläßlich anpaßt
anschloß anschluß anschlußpunkt auffaßt auffrißt aufgefaßt aufgepaßt aufpaßt aufschluß aufschlußreich
ausfluß ausschluß ausschuß bauchschuß baßgitarre baßgitarrist baßspieler beeinflußbar beeinflußt
beeinflußte befaßt beschiß beschloß beschluß beschuß bewußt bewußte bewußten bewußter bewußtes bewußtlos
bewußtlose bewußtlosigkeit bewußtsein bewußtseins bewußtseinserweiterung bierfaß biß bißchen blattschuß
bluterguß blutfluß butterfaß daß dienstschluß drogenmißbrauch drogenmißbrauchs durchläßt durchnäßt
durchschuß einfluß einflußreich einflußreiche einflußreichste einflußreichster einlaß einläßt einschloß
einschluß einschuß einschußlöcher einzelschuß energiefluß entläßt entriß entschloß entschluß erdnuß
erdnußbutter erfaßt erfaßte erfaßten ergoß erguß erlaß erläßt erpreßt erpreßte erschloß erschoß exzeß
eßbar eßbare eßbarem eßgeschirr eßlöffel eßsaal eßt eßtisch eßzimmer fairneß fallenläßt faßbar
faßbare faßbier faßt faßte faßten fitneß fitneßclub fitneßraum fitneßstudio fluß flußabwärts flußarm
flußarme flußaufwärts flußbett flußfahrt flußkrebse flußlandschaft flußlauf flußufer freßt friß frißt
fäßchen gebiß gefaßt gefaßten gehaßt gehißt geküßt gemußt genickschuß genoß genuß genußsucht genüßlich
gepaßt gepreßt gerichtsbeschluß geschäftsabschluß geschäftsschluß gestreßt gestreßte gewehrschuß gewiß
gewißheit gewißlich gewußt gnadenschuß grundriß gräßlich gräßliche gräßlichen gräßlicher gräßliches
gräßlichsten gutenachtkuß gußeisern gußeiserner gäßchen handkuß haselnuß haßliebe haßt haßte haßten
haßtest heilungsprozeß hexenschuß hinterläßt hißt hosteß häßlich häßliche häßlichen häßlicher häßliches
häßlichkeit häßlichste imbiß imbißbude informationsfluß iß ißt kabelanschluß kanonenschuß
kindesmißbrauch kindesmißbrauchs klassenbewußtsein kokosnuß koloß kompaßnadel kompromiß komteß
kongreß kongreßabgeordnete kongreßabgeordneten kongreßabgeordneter kongreßmitglieder kopfschuß
kreiselkompaß kurzschluß küßchen küßt küßte küßten küßtest ladenschluß laufpaß laßt losläßt läßt
machtmißbrauch meßbaren meßdiener meßgerät meßgeräte meßlatte meßwein meßwerte mißachten mißachtet
mißachtete mißachteten mißachtung mißbilligen mißbilligt mißbilligte mißbilligung mißbrauch mißbrauche
mißbrauchen mißbrauchs mißbraucht mißbrauchte mißbrauchten mißerfolg mißerfolge mißerfolgen mißernte
mißfallen mißfällt mißgeburt mißgeburten mißgeschick mißgeschicke mißglückt mißglückten mißgunst
mißhandeln mißhandelt mißhandlung mißhandlungen mißlichen mißlingen mißlingt mißlungen mißlungene mißmut
mißratenen mißstände mißt mißtrauen mißtrauisch mißtrauische mißtraute mißverstanden mißverstandene
mißverstehen mißverstehst mißversteht mißverständnis mißverständnisse mißverständnisses mordprozeß
muskatnuß muß mußt mußte mußten mußtest mußtet müßt müßte müßten müßtest müßtet nachlaß narzißtisch
nebenfluß paßbild paßfoto paßkontrolle paßt paßte paßten paßwort paßwörter pflichtbewußt
pflichtbewußte pflichtbewußtsein potthäßlich preßlufthammer preßt prozeß pulverfaß ratschluß rausläßt
rausschmiß redaktionsschluß reinläßt reisepaß reißverschluß rußland rußlands samenerguß schiß
schlachtroß schluß schlußchor schlußendlich schlußfolgerung schlußfolgerungen schlußkapitel
schlußlicht schlußpfiff schlußplädoyer schlußstrich schlußwort schmiß schnappschuß schraubverschluß
schulabschluß schulschluß schuß schußbahn schußbereit schußfeld schußlinie schußverletzung
schußverletzungen schußwaffe schußwaffen schußwechsel schußweite schußwunde schußwunden selbstbewußt
selbstbewußte selbstbewußter selbstbewußtes selbstbewußtsein sendeschluß seßhaft sodaß sprößling
sprößlinge startschuß stewardeß straferlaß strafprozeßordnung streifschuß streß stromanschluß
telefonanschluß torschuß trugschluß umfaßt umfaßte umfaßten umriß umschloß unbewußt unbewußte unbewußten
unbewußtes unerläßlich unermeßlich unermeßliche unermeßlichen unfaßbar ungewiß ungewißheit
unmißverständlich unterbewußtsein unterlaß untersuchungsausschuß unvergeßlich unvergeßliche
unvergeßlichen unvergeßlicher unverläßlich veranlaßt veranlaßte veranlaßten verantwortungsbewußt
verantwortungsbewußten verantwortungsbewußtsein verblaßt verblaßte verdruß verfaßt verfaßten vergeßlich
vergeßt vergiß vergißt vergoß verhaßt verhaßte verhaßten verlaß verlaßt verläßlich verläßliche
verläßlicher verläßt vermißt vermißte vermißten vermißtenanzeige vermißter verpaßt verpaßte verpaßten
verpiß verschloß verschluß verschlußsache verschlußzeit vertragsabschluß vorschuß walroß weißrußland
wißt wußte wußten wußtest wußtet wäßrig wüßte wüßten wüßtest wüßtet zerfrißt zerriß zuckerguß zuläßt
zurückläßt zusammengefaßt zusammenschluß zuschuß zündschloß überdruß überfluß überlaß überlaßt überläßt
überschuß";

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn only_what_the_reform_replaced_is_held_back() {
        assert!(WORDS.split_whitespace().count() > 400);
        for word in WORDS.split_whitespace() {
            assert!(contains(word) && word.contains('ß') && word == word.to_lowercase(), "{word}");
        }
        for word in [
            "dass", "straße", "groß", "weiß", "fuß", "außer", "draußen", "heißen", "ließ", "maß", "maßnahme", "gemäß",
            "spaß", "schließlich", "dreißig", "strauß", "soße", "süß", "müßig", "verschleiß",
            // Right in Austria, other words, names.
            "geschoß", "erdgeschoß", "löß", "schoß", "floß", "haß", "roß", "voß", "heß", "elsaß", "",
        ] {
            assert!(!contains(word), "{word}");
        }
    }
}
