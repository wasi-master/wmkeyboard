package com.wasimaster.wmkeyboard.core.prediction

/**
 * German spellings the 1996 reform replaced (#481): *daß* is *dass* now,
 * *muß* is *muss*, *Schluß* is *Schluss*.
 *
 * AOSP's German list leaves them out, but the German counted from subtitles
 * did not: `de_full` holds hundreds, `de_aosp_v2` took `daß` and `muß` from
 * it, and so did the word pairs and triples. Those files are published under
 * pinned hashes and stay as they are, so the engine holds the words back.
 *
 * Every word here was checked on its own, and none follows from a rule. The
 * reform changed `ß` after a short vowel only, so *Straße*, *groß*, *weiß*,
 * *außer*, *heißen*, *ließ* and *Maß* are right, and so is the first `ß` of
 * *Reißverschluß*. Nor is this list complete. It leaves out:
 * - what is still right somewhere: *Geschoß* and its compounds and *Löß*;
 * - what is also another word: *schoß* (*Schoß*), *floß* (*Floß*);
 * - what is also a name: *Haß*, *Kuß*, *Nuß*, *Roß*, *Baß*, *Boß*, *Naß*,
 *   *Blaß*, *Kraß*, *Riß*, *Goß*, *Küß*, *Sproß*, *Troß*, *Heß*, *Voß*,
 *   *Elsaß* and names of places, and the surnames *Schloß*, *Faß*, *Laß*,
 *   *Paß* and *Kompaß*, which are family names today;
 * - spellings that were never right, such as `müßen` and `tschüß`.
 *
 * Swiss German writes no `ß` at all, so it has none of these.
 */
internal object OldGermanSpellings {

    /** The language these are spellings of. */
    const val LANGUAGE = "de"

    /** Every one of them. */
    val words: Set<String> by lazy { PackedWordSet.of(WORDS.split(' ', '\n').toSet()) }

    /** Whether [key], in lower case, is one of them. */
    operator fun contains(key: String): Boolean = 'ß' in key && key in words

    private const val WORDS = """abfluß abflußrinne abflußrohr abriß abschiedskuß abschluß abschlußarbeit abschlußball abschlußbericht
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
überschuß"""
}
