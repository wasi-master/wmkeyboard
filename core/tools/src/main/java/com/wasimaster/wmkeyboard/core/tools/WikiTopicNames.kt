package com.wasimaster.wmkeyboard.core.tools

/**
 * The names Explore (#2023) asks for a topic by, for each wiki and language.
 *
 * A line is a wiki's subdomain, then its names, each after the letter of what it
 * is: a capital for a category of a topic ([WikiTopic.code]), `c` for the wiki's word
 * for "Category", and the other small letters for the words [WikiExplore] narrows
 * a topic of Wikipedia by. A wiki with no names still has its line, which says
 * that it is there.
 *
 * Taken from Wikidata's links between the wikis (public domain, CC0) in
 * December 2026, less the categories that had next to nothing in them.
 */
@Suppress("MaxLineLength", "LargeClass")
internal object WikiTopicNames {

    class Names(private val entries: List<String>) {
        fun names(code: Char): List<String> = entries.filter { it.startsWith("$code:") }.map { it.substring(2) }
    }

    /** The names on [project] in [lang], or null when there is no such wiki. */
    fun of(project: WikiProject, lang: String): Names? {
        val table = when (project) {
            WikiProject.WIKIPEDIA -> WIKIPEDIA
            WikiProject.WIKISOURCE -> WIKISOURCE
            WikiProject.WIKIBOOKS -> WIKIBOOKS
            WikiProject.WIKTIONARY -> WIKTIONARY
        }
        val line = table.lineSequence().firstOrNull { it.isNotEmpty() && it.substringBefore('|') == lang } ?: return null
        return Names(line.split('|').drop(1))
    }

    private const val WIKIPEDIA = """
ab|c:Акатегориа|f:Афилософиа|P:Апоемақәа|P:Апоезиа|T:Ажәабжьқәа|T:Алакәқәа|T:Ароманқәа|T:Ажәамаанақәа|T:Алегендақәа|H:Аҭоурых|S:Аҭҵаарадырра|F:Афилософиа|M:Амифқәа реизга|B:Ашәҟәқәа|A:Аҟазара|A:Акультура
ace|f:Kalam
af|c:Kategorie|p:Poësie|l:Liefde|n:Roman|s:Kortverhaal|f:Filosofie|m:Mitologie|P:Poësie|T:Sprokies|T:Romans|H:Geskiedenis|S:Wetenskap|F:Filosofie|M:Mitologie|B:Boeke|A:Die kunste|A:Kuns|A:Kultuur
als|c:Kategorie|p:Poesie|l:Liebe|n:Roman|f:Philosophie|m:Mythologie|T:Märli|T:Epik, Roman|H:Gschicht|S:Wisseschaft|F:Philosophi|M:Mythologi|B:Buech|A:Kunscht|A:Kultur
alt|c:Категория|S:Билим
am|c:መደብ|p:ቅኔ|l:ፍቅር|f:ፍልስፍና|m:አፈ፡ታሪክ|H:ታሪክ|S:ሳይንስ|F:ፍልስፍና|A:ባሕል
an|c:Categoría|p:Poesía|l:Amor|n:Novela|s:Cuento|f:Filosofía|m:Mitolochía|P:Poemas|P:Poesía|T:Cuentos|T:Novelas|T:Lechendas|H:Historia|S:Ciencias|F:Filosofía|M:Mitolochía|B:Libros|A:Arte|A:Cultura
ang|c:Flocc|l:Lufu|f:Ūðwitegung|H:Stǣr|S:Witancræft|B:Bēc|A:Cræft|A:Sidaþing
anp|f:दर्शन
ar|c:تصنيف|p:شعر|l:حب|n:رواية|s:قصة قصيرة|f:فلسفة|m:علم الأساطير|P:قصائد|P:شعر|T:قصص قصيرة|T:حكايات|T:روايات|T:حكاية رمزية|T:سير بطولية وأساطير شعبية|H:تاريخ|S:علوم|F:فلسفة|M:الأساطير ودراستها|B:كتب|A:فنون|A:فن|A:ثقافة
arc|c:ܣܕܪܐ|S:ܝܕܥܬܐ
ary|c:تصنيف|p:شيعر|l:حب|n:رواية|s:قصة قصيرة|f:لفلسفة|P:شيعر|T:قصة قصيرة|T:رواية|T:أساطير شعبية|H:تاريخ|S:لعولوم|F:لفلسفة|M:أساطير|B:كتوبا|A:لفنون|A:لفن|A:تقافة
arz|c:تصنيف|p:شعر|l:حب|n:روايه|s:قصه قصيره|f:فلسفه|m:ميثولوجيا|P:شعر|T:قصص قصيره|T:روايات|T:اساطير|H:تاريخ|S:علوم|F:فلسفه|M:ميثولوجيا|B:كتب|A:فنون|A:فن|A:ثقافه
as|c:শ্ৰেণী|p:কবিতা|l:প্ৰেম|n:উপন্যাস|s:চুটিগল্প|f:দৰ্শন|P:কবিতা|T:চুটিগল্প|T:সাধু|T:উপন্যাস|T:কিংবদন্তি|H:ইতিহাস|S:বিজ্ঞান|F:দৰ্শন|M:পৌৰাণিক কথা|B:গ্ৰন্থ|A:কলা|A:সংস্কৃতি
ast|c:Categoría|p:Poesía|l:Amor|n:Novela|s:Cuentu|f:Filosofía|m:Mitoloxía|P:Poesía|T:Lleendes|H:Historia|S:Ciencia|F:Filosofía|M:Mitoloxía|B:Llibros|A:Arte|A:Cultura
av|c:Категория|l:Рокьи|f:Философия|H:История|S:ГIелму|F:Философия|A:Маданият
avk|f:Trakopa
awa|c:श्रेणी|p:कविता|n:उपन्यास|f:दर्शन|A:संस्कृति
ay|c:Categoría|p:Jarawi|f:Lup'intawi|H:Nayra sarnaqawi|S:Yatxatawi|F:Lup'intawi|A:Yäpa|A:Yati
az|c:Kateqoriya|p:Nəzm|l:Sevgi|n:Roman|s:Hekayə|f:Fəlsəfə|m:Mifologiya|P:Şeirlər|P:Poeziya|T:Hekayələr|T:Nağıllar|T:Romanlar|T:Təmsillər|T:Əfsanələr|H:Tarix|S:Elm|F:Fəlsəfə|M:Mifologiya|B:Kitablar|A:İncəsənət|A:Sənət|A:Mədəniyyət
azb|c:بؤلمه|p:شعر|l:عشق|n:رومان|s:حیکایه|f:فلسفه|m:میفولوژی|T:حکایه‌لر|T:ناغیللار|T:تمثیللر|T:افسانه‌لر|H:تاریخ|S:علم|F:فلسفه|M:میتولوژی|B:کیتاب|A:هۆنر|A:فرهنگ
ba|c:Категория|p:Шиғриәт|l:Мөхәббәт|n:Роман|s:Хикәйә|f:Фәлсәфә|m:Мифология|P:Шиғырҙар|P:Шиғриәт|T:Хикәйәләр|T:Әкиәттәр|T:Романдар|T:Риүәйәттәр|H:Тарих|S:Фән|F:Фәлсәфә|M:Мифология|B:Китаптар|A:Сәнғәт|A:Мәҙәниәт
ban|c:Kategori|p:Kidung|s:Cerpén|f:Filsafat|P:Kidung|H:Babad|S:Sains|F:Filsafat|A:Seni|A:Budaya
bar|c:Kategorie|l:Liab|s:Kuazgschicht|f:Philosophie|m:Mythologie|P:Gedicht|T:Märchen|T:Roman, Epik|T:Fabel|H:Geschichte|S:Wissenschaft|F:Philosophie|M:Mythologie|B:Buch|A:Kunst|A:Kultur
bat-smg|c:Kateguorėjė|p:Puoezėjė|l:Meilė|n:Ruomans|s:Apsakīms|f:Filosuopėjė|m:Mituoluogėjė|P:Puoezėjė|H:Istuorėjė|S:Muokslos|F:Fėluosuopėjė|M:Mituoluogėjė|B:Kningas|A:Mens|A:Koltūra
bbc|f:Risa
bcl|c:Kategorya|p:Rawitdawit|l:Pagkamoot|n:Nobela|f:Pilosopiya|m:Mitolohiya|S:Siyensya|F:Pilosopiya|A:Arte|A:Kultura
be|c:Катэгорыя|p:Паэзія|l:Любоў|n:Раман|s:Апавяданне|f:Філасофія|m:Міфалогія|P:Вершы|P:Паэзія|T:Апавяданні|T:Казкі|T:Раманы|T:Байкі|T:Легенды|H:Гісторыя|S:Навука|F:Філасофія|M:Міфалогія|B:Кнігі|A:Мастацтва|A:Культура
be-tarask|c:Катэгорыя|p:Паэзія|l:Любоў|n:Раман|s:Апавяданьне|f:Філязофія|m:Міталёгія|P:Вершы|P:Паэзія|T:Апавяданьні|T:Казкі|T:Раманы|T:Байкі|T:Легенды|H:Гісторыя|S:Навука|F:Філязофія|M:Міталёгія|B:Кнігі|A:Мастацтва|A:Культура
bew|c:Bangsaan|p:Sair|s:Cerpen|f:Pilsapat|P:Sair|A:Seni|A:Budaya
bg|c:Категория|p:Поезия|l:Любов|n:Роман|s:Разказ|f:Философия|m:Митология|P:Стихотворения|P:Поезия|T:Разкази|T:Приказки|T:Романи|T:Басни|T:Легенди|H:История|S:Наука|F:Философия|M:Митология|B:Книги|A:Изкуство|A:Култура
bh|c:श्रेणी|p:कबिताई|l:नेह|n:उपन्यास|s:कहानी|f:दर्शन|P:कबितई|T:उपन्यास|H:इतिहास|S:बिज्ञान|F:दर्शन|M:कथा|B:किताब|A:कला|A:संस्कृति
bi|c:Category|f:Filosofi|H:Histri|S:Saens|B:Buk|A:Kalja
bjn|c:Tumbung|p:Puisi|n:Nupil|s:Kisah handap|m:Mitologi|S:Ilmu|M:Mitologi|A:Sani
blk|c:ကဏ္ဍ|f:သဘာဝတ္ထဗေဒ|P:ကဗျာ|H:သမဲင်ꩻ|S:သိပ္ပံ|F:သဘာဝတ္ထဗေႏဒ|A:အနုပညာႏ|A:ယေန်ႏငဲးတာႏ
bm|c:Catégorie|H:Tariku|S:Dɔnniya
bn|c:বিষয়শ্রেণী|p:কবিতা|l:ভালোবাসা|n:উপন্যাস|s:ছোটগল্প|f:দর্শন|m:পুরাণবিদ্যা|P:কবিতা|P:কাব্য|L:প্রেমের কবিতা|T:ছোটগল্প|T:রূপকথা|T:উপন্যাস|T:উপকথা|T:কিংবদন্তি|H:ইতিহাস|S:বিজ্ঞান|F:দর্শন|M:পৌরাণিক কাহিনি|B:বই|A:শিল্পকলা|A:কলা (শিল্প)|A:সংস্কৃতি
bo|c:རིགས་དབྱེ།|p:སྙན་ངག|l:བརྩེ་དུང་།|f:མཚན་ཉིད་རིག་པ།|P:སྙན་ངག་པ།|H:ལོ་རྒྱུས།|S:ཚན་རིག|F:མཚན་ཉིད་རིག་པ།|B:དེབ།|A:སྒྱུ་རྩལ།|A:རིག་གནས།
bpy|c:থাক|p:কবিতা|H:ইতিহাস|S:বিজ্ঞান|F:দর্শন|A:কলা|A:সংস্কৃতি
br|c:Rummad|p:Barzhoniezh|l:Karantez|n:Romant|s:Danevell|f:Prederouriezh|m:Gwengelouriezh|P:Barzhonegoù|P:Barzhoniezh|T:Danevelloù|T:Kontadennoù|T:Romantoù|T:Fablennoù|T:Mojennoù|H:Istor|S:Skiantoù|F:Prederouriezh|M:Gwengelouriezh|B:Levrioù|A:Arzoù|A:Arz|A:Sevenadur
bs|c:Kategorija|p:Poezija|l:Ljubav|n:Roman|s:Pripovijetka|f:Filozofija|m:Mitologija|P:Poezija|T:Romani|T:Legende|H:Historija|S:Nauka|F:Filozofija|M:Mitologija|B:Knjige|A:Umjetnost|A:Kultura
btm|c:Kategori|p:Puisi|l:Holong|n:Novel|f:Filsafat|m:Mitologi
bxr|c:Категори|p:Уран шүлэг|l:Дуран|n:Роман|f:Гүн ухаан|m:Мифологи|H:Түүхэ|S:Шэнжэлхэ ухаан|F:Гүн ухаан|M:Үльгэр онтохон|A:Уралиг|A:Соёл
ca|c:Categoria|p:Poesia|l:Amor|n:Novel·la|s:Conte|f:Filosofia|m:Mitologia|P:Poemes|P:Poesia|T:Contes|T:Novel·les|T:Faules|T:Llegendes|H:Història|S:Ciència|F:Filosofia|M:Mitologia|B:Llibres|A:Art|A:Cultura
cbk-zam|c:Categoría|H:Historia|F:Filosofia|A:El Artes|A:Cultura
cdo|c:分類|p:Sĭ|l:Ái|f:Diék-hŏk|m:神話|T:Diòng-suók|H:Lĭk-sṳ̄|S:Kuŏ-hŏk|F:Diék-hŏk|M:Sìng-uâ|B:Cṳ̆|A:Ùng-huá
ce|c:Категори|p:Поэзи|l:Безам|n:Роман|s:Дийцар|f:Философи|m:Мифологи|H:Истори|S:Ӏилма|F:Философи|M:Мифологи|B:Книгаш|A:Говзалла|A:Оьздангалла
ceb|c:Kategoriya|p:Balak|n:Sugilambong|f:Pilosopiya|P:Balak|T:Mga leyenda|H:Kasaysayan|S:Kaalamdag|F:Pilosopiya|M:Mitolohiya|B:Mga libro|A:Mga arte|A:Kultura
ch|c:Katigoria|H:Estoria|A:Kuttura
chr|c:Category|p:ᏕᎪᏪᎸ ᏗᎧᏃᎮᎸᏍᎩ|f:ᎤᏬᎳᏨᎯ|H:ᎧᏃᎮᏍᎩ|S:ᏂᎦᎥ ᎠᎦᏎᏍᏔᏅ|F:ᎤᏬᎳᏨᎯ|B:ᏗᎪᏪᎵ
ckb|c:پۆل|p:شیعر|l:خۆشەویستی|n:ڕۆمان|s:کورتەچیرۆک|f:فەلسەفە|m:ئەفسانەزانی|P:شیعرەکان|P:شیعر|T:کورتەچیرۆکەکان|T:چیرۆکی ئەفسانەیی|T:ڕۆمانەکان|T:ئەفسانەکان|H:مێژوو|S:زانست|F:فەلسەفە|M:میتۆلۆژیا|B:کتێبەکان|A:ھونەرەکان|A:چاند
co|c:Categoria|p:Puesia|l:Amore|f:Filosofia|m:Mitulugia|P:Puesia|H:Storia|S:Scienze|F:Filosofia|M:Mitulugia|B:Libru|A:Arte|A:Cultura
crh|c:Kategoriya|p:Şiiriyet|l:Sevgi|n:Roman|f:Felsefe|m:Mifologiya|H:Tarih|S:İlimler|F:Felsefe|B:Kitaplar|A:Sanat|A:Medeniyet
cs|c:Kategorie|p:Poezie|l:Láska|n:Román|s:Povídka|f:Filozofie|m:Mytologie|P:Básně|P:Poezie|T:Povídky|T:Pohádky|T:Romány|T:Bajky|H:Historie|S:Věda|F:Filozofie|M:Mýty a pověsti|B:Knihy|A:Umění|A:Kultura
csb|c:Kategòrëjô|l:Miłota|n:Pòwiesc|s:Òpòwiôdanié|f:Filozofiô|m:Mitologiô|H:Historiô|S:Nôùka|F:Filozofiô|M:Mitologiô|B:Ksążczi|A:Kùńszt|A:Kùltura
cu|c:Катигорїꙗ|f:Любомѫдриѥ|P:Пїисїꙗ|H:Їсторїꙗ|F:Фїлософїꙗ|B:Кънигꙑ|A:Хѫдожьство
cv|c:Категори|p:Поэзи|l:Юрату|n:Роман|s:Калав|f:Философи|m:Халаплăх|P:Сăвăсем|P:Поэзи|T:Калавсем|T:Юмахсем|T:Романсем|T:Легендăсем|H:Истори|S:Ăслăх|F:Философи|M:Мифологи|B:Кĕнекесем|A:Ӳнер|A:Культура
cy|c:Categori|p:Barddoniaeth|l:Cariad|n:Nofel|s:Stori fer|f:Athroniaeth|m:Mytholeg|P:Cerddi|P:Barddoniaeth|T:Straeon byrion|T:Straeon tylwyth teg|T:Nofelau|T:Chwedlau|H:Hanes|S:Gwyddoniaeth|F:Athroniaeth|M:Mytholeg|B:Llyfrau|A:Y celfyddydau|A:Diwylliant
da|c:Kategori|p:Poesi|l:Kærlighed|n:Roman|s:Novelle|f:Filosofi|m:Mytologi|P:Digte|P:Poesi|T:Noveller|T:Eventyr|T:Romaner|T:Folkesagn|H:Historie|S:Videnskab|F:Filosofi|M:Mytologi|B:Bøger|A:Kunst|A:Kultur
dag|c:Pubu|P:Yɛltɔɣitaɣimalisi
de|c:Kategorie|p:Poesie|l:Liebe|n:Roman|s:Kurzgeschichte|f:Philosophie|m:Mythologie|P:Gedicht|T:Kurzgeschichte|T:Märchen|T:Roman, Epik|T:Fabel|T:Legende|H:Geschichte|S:Wissenschaft|F:Philosophie|M:Mythologie
diq|c:Kategoriye|p:Şıir|n:Roman|f:Felsefe|m:Mitolociye|P:Şıir|T:Şanıke|T:Roman|H:Tarix|S:Zanışiye|F:Felsefe|M:Mitolociye|B:Kıtabi|A:Huner|A:Zagon
dsb|c:Kategorija|T:Bajka|H:Stawizny|S:Wědomnosć|F:Filozofija|M:Mytologija|B:Knigły|A:Wuměłstwo|A:Kultura
dtp|p:Sisindiron|f:Falsafah
dty|c:श्रेणी|f:दर्शन|H:इतिहास|S:विज्ञान|A:कला|A:संस्कृति
dz|c:Category|A:སྒྱུ་རྩལ
el|c:Κατηγορία|p:Ποίηση|l:Αγάπη|n:Μυθιστόρημα|s:Διήγημα|f:Φιλοσοφία|m:Μυθολογία|P:Ποιήματα|P:Ποίηση|T:Διήγημα|T:Παραμύθια|T:Μυθιστορήματα|T:Θρύλοι|H:Ιστορία|S:Επιστήμη|F:Φιλοσοφία|M:Μυθολογία|B:Βιβλία|A:Τέχνες|A:Τέχνη|A:Πολιτισμός
eml|c:Categoria|f:Filosofî|H:STORIA|F:FILOSOFIA|A:ARTE|A:Cultüra
en|c:Category|p:Poetry|l:Love|n:Novel|s:Short story|f:Philosophy|m:Mythology|P:Poems|P:Poetry|L:Love poems|T:Short stories|T:Fairy tales|T:Novels|T:Fables|T:Legends|H:History|S:Science|F:Philosophy|M:Mythology|B:Books|A:The arts|A:Art|A:Culture
eo|c:Kategorio|p:Poezio|l:Amo|n:Romano|s:Novelo|f:Filozofio|m:Mitologio|P:Poemoj|P:Poezio|T:Rakontoj|T:Fabeloj|T:Romanoj|T:Fabloj|T:Legendoj|H:Historio|S:Scienco|F:Filozofio|M:Mitologio|B:Libroj|A:Arto|A:Kulturo
es|c:Categoría|p:Poesía|l:Amor|n:Novela|s:Cuento|f:Filosofía|m:Mitología|P:Poemas|P:Poesía|T:Cuentos|T:Cuentos de hadas|T:Novelas|T:Fábulas|T:Leyendas|H:Historia|S:Ciencia|F:Filosofía|M:Mitología|B:Libros|A:Arte|A:Cultura
et|c:Kategooria|p:Luule|l:Armastus|n:Romaan|s:Novell|f:Filosoofia|m:Mütoloogia|P:Luuletused|P:Luule|T:Jutustused|T:Muinasjutud|T:Romaanid|T:Legendid|H:Ajalugu|S:Teadus|F:Filosoofia|M:Mütoloogia|B:Raamatud|A:Kunst|A:Kultuur
eu|c:Kategoria|p:Olerkigintza|l:Maitasun|n:Eleberri|s:Ipuin|f:Filosofia|m:Mitologia|P:Poesiak|P:Olerkigintza|T:Ipuinak|T:Maitagarri-ipuinak|T:Eleberriak|T:Alegiak|T:Kondairak|H:Historia|S:Zientziak|F:Filosofia|M:Mitologia|B:Liburuak|A:Arteak|A:Kultura
ext|c:Categoría|p:Poesía|l:Amol|f:Filosofia|m:Mitología|P:Puesia|H:Estória|S:Céncias|F:Filosofia|M:Mitologia|A:Artis|A:Coltura
fa|c:رده|p:شعر|l:عشق|n:رمان|s:داستان کوتاه|f:فلسفه|m:اسطوره‌شناسی|P:شعرها|P:شعر|L:شعرهای عاشقانه|T:داستان‌های کوتاه|T:متل|T:رمان‌ها|T:حکایت|T:افسانه‌ها|H:تاریخ|S:علوم|F:فلسفه|M:اسطوره‌شناسی|B:کتاب‌ها|A:فعالیت‌های هنری|A:هنر|A:فرهنگ
ff|c:Category|H:Taariika|S:Siyansi
fi|c:Luokka|p:Runous|l:Rakkaus|n:Romaani|s:Novelli|f:Filosofia|m:Mytologia|P:Runot|P:Runous|T:Novellit|T:Sadut|T:Romaanit|T:Faabelit|H:Historia|S:Tiede|F:Filosofia|M:Mytologia|B:Kirjat|A:Taide|A:Kulttuuri
fiu-vro|c:Katõgooria|f:Filosoofia|m:Mütoloogia|P:Luulõq|T:Jutusõq|T:Romaaniq|H:Aolugu|S:Tiidüs|F:Filosoofia|M:Mütoloogia|B:Raamaduq|A:Kunst|A:Kultuur
fj|c:Category|f:Filosofi|S:Vakadidike|F:Filosofi|A:Cakacakaniliga|A:Itovo vakavanua
fo|c:Bólkur|n:Skaldsøga|f:Heimspeki|T:Ævintýr|T:Skaldsøgur|H:Søga|S:Vísind|F:Heimspeki|M:Gudalæra|B:Bøkur|A:List|A:Mentan
fr|c:Catégorie|p:Poésie|l:Amour|n:Roman|s:Nouvelle|f:Philosophie|m:Mythologie|P:Poème|P:Poésie|T:Nouvelle|T:Conte merveilleux|T:Roman|T:Fable|T:Légende|H:Histoire|S:Science|F:Philosophie|M:Mythologie|B:Livre|A:Art|A:Culture
frp|c:Catègorie|f:Filosofia|m:Mitologia|P:Poèsia|H:Histouère|S:Science|F:Filosofia|B:Lévro|A:Ârt|A:Cultura
frr|c:Kategorie|f:Filosofii|H:Histoore|S:Wedenskap|F:Filosofii|M:Mütologii|A:Konst|A:Kultuur
fur|c:Categorie|f:Filosofie|m:Mitologjie|P:Poesie|H:Storie|S:Siencis|F:Filosofie|M:Mitologjie|A:Art|A:Culture
fy|c:Kategory|p:Poëzy|l:Leafde|n:Roman|s:Koart ferhaal|f:Filosofy|m:Mytology|P:Gedicht|P:Poëzy|T:Koart ferhaal|T:Mearke|T:Roman|T:Fabel|T:Leginde|H:Skiednis|S:Wittenskip|F:Filosofy|M:Mytology|B:Boek|A:Keunst|A:Kultuer
ga|c:Catagóir|p:Filíocht|l:Grá|n:Úrscéal|s:Gearrscéal|f:Fealsúnacht|m:Miotaseolaíocht|P:Dánta|P:Filíocht|T:Gearrscéalta|T:Úrscéalta|T:Finscéalta|H:Stair|S:Eolaíocht|F:Fealsúnacht|M:Miotaseolaíocht|B:Leabhair|A:Na hEalaíona|A:Ealaín|A:Cultúr
gag|c:Kategoriya|H:İstoriya|S:Bilim|A:Senat|A:Kultura
gan|c:分類|p:詩|l:愛|n:長篇小說|s:短篇小說|f:哲學|P:詩|H:歷史|S:科學|F:哲學|B:書|A:藝術|A:文化
gcr|c:Katégori|p:Poézi|l:Lanmou|n:Roman|f:Filozofi|m:Mytoloji|H:Istwè|F:Filozofi|A:Lar
gd|c:Roinn-seòrsa|p:Bàrdachd|l:Gràdh|n:Nobhail|f:Feallsanachd|m:Miotas-eòlas|P:Bàrdachd|H:Eachdraidh|S:Eòlas|F:Feallsanachd|M:Miotas-eòlas|A:Ealain|A:Cultar
gl|c:Categoría|p:Poesía|l:Amor|n:Novela|s:Conto|f:Filosofía|m:Mitoloxía|P:Poemas|P:Poesía|T:Contos|T:Contos de fadas|T:Novelas|T:Fábulas|T:Lendas|H:Historia|S:Ciencia|F:Filosofía|M:Mitoloxía|B:Libros|A:Arte|A:Cultura
glk|c:جرگه|H:تارئخ|F:فلسفه ؤ وير|A:هۊنر|A:هونر
gn|c:Ñemohenda|p:Ñe'ẽpoty|l:Mborayhu|n:Tembiasagua'u|s:Mombe'urã|f:Arandupykuaaty|m:Mombe'ugua'ukuaa|H:Tembiasakue|S:Tembikuaaty|F:Arandupykuaaty|M:Mombe'ugua'u|B:Aranduka|A:Tembiapoporã|A:Tembiapo
gom|p:कविता|l:Mog|n:कादंबरी
gor|c:Dalala|A:Seni|A:Budaya
got|c:𐌷𐌰𐌽𐍃𐌰|f:𐍆𐍂𐍉𐌳𐌰𐌻𐌿𐌱𐍉|B:𐌱𐍉𐌺𐍉𐍃
gu|c:શ્રેણી|l:પ્રેમ|n:નવલકથા|T:નવલકથા|H:ઇતિહાસ|S:વિજ્ઞાન|F:તત્વજ્ઞાન|M:પૌરાણિક કથા|B:પુસ્તક|A:કલા|A:સંસ્કૃતિ
guc|c:Akotchajülee sünülia|f:Piloosopia|H:Kuwentamaajatü|S:Atüjaapülee|F:Ayaawataaka aa'in|B:Karalou'ta|A:Sukumajaala wayuu
guw|c:Adà|l:Owanyi|n:Otànwe|T:Owe lẹ
gv|c:Ronney|p:Feeleeaght|n:Noaskeeal|f:Fallsoonys|m:Feayn-skeealleydaght|P:Feeleeaght|T:Skeealyn giare|T:Noaskeealyn|T:Shenn-skeealyn|H:Shennaghys|S:Sheanse|F:Fallsoonys|M:Feayn-skeealleydaght|B:Lioaryn|A:Ny h-ellynyn|A:Ellyn|A:Cultoor
ha|c:Rukuni|p:Waƙa|l:So|n:Ƙagaggen Labari|s:Gajeren labari|f:Falsafa|S:Kimiyya|F:Falsafa|B:Litattafai|A:Al'ada
hak|c:分類|p:Sṳ̂|l:Oi|f:Chet-ho̍k|H:Li̍t-sṳ́|S:Khô-ho̍k|F:Chet-ho̍k|B:Sû|A:Ngi-su̍t|A:Vùn-fa
haw|c:Māhele|S:Akeakamai|A:Pāheona
he|c:קטגוריה|p:שירה|l:אהבה|n:רומן|s:סיפור קצר|f:פילוסופיה|m:מיתולוגיה|P:פואמות|P:שירה|T:סיפורים קצרים|T:מעשיות ואגדות|T:רומנים (סוגה ספרותית)|T:משלים|H:היסטוריה|S:מדע|F:פילוסופיה|M:מיתולוגיה|B:ספרים|A:אמנות|A:תרבות
hi|c:श्रेणी|p:काव्य|l:प्यार|n:उपन्यास|s:लघुकथा|f:दर्शनशास्त्र|m:पौराणिक कथाएँ|P:कविताएँ|P:काव्य|T:लघुकथाएँ|T:परी कथाएँ|T:उपन्यास|T:अनुश्रुतियाँ|H:इतिहास|S:विज्ञान|F:दर्शन|M:पौराणिक कथाएँ|B:पुस्तकें|A:कला|A:ललित कला|A:संस्कृति
hif|c:vibhag|p:Poetry|l:Pyar|n:Novel|f:Darsansastr|m:Mythology|H:Itihaas|S:Science|F:Philosophy|A:Art|A:Sanskriti
hr|c:Kategorija|p:Poezija|l:Ljubav|n:Roman|s:Kratka priča|f:Filozofija|m:Mitologija|P:Poezija|P:Pjesništvo|T:Kratke priče|T:Bajke|T:Romani|T:Legende|H:Povijest|S:Znanost|F:Filozofija|M:Mitologija|B:Knjige|A:Umjetnost|A:Kultura
hsb|c:Kategorija|f:Filozofija|H:Stawizny|S:Wědomosć|F:Filozofija|M:Mytologija|B:Kniha|A:Wuměłstwo|A:Kultura
ht|c:Kategori|p:Pwezi|l:Lanmou|n:Woman|s:Nouvèl|f:Filozofi|P:Pwezi|H:Istwa|S:Syans|F:Filozofi|M:Mitoloji|A:La|A:Kilti
hu|c:Kategória|p:Költészet|l:Szeretet|n:Regény|s:Novella|f:Filozófia|m:Mitológia|P:Versek|P:Költészet|T:Elbeszélések|T:Mesék|T:Regények|T:Legendák|H:Történelem|S:Tudomány|F:Filozófia|M:Mitológia|B:Könyvek|A:Művészet|A:Kultúra
hy|c:Կատեգորիա|p:Պոեզիա|l:Սեր|n:Վեպ|s:Պատմվածք|f:Փիլիսոփայություն|m:Դիցաբանություն|P:Բանաստեղծություններ|P:Պոեզիա|T:Պատմվածքներ|T:Հեքիաթներ|T:Վեպեր|T:Առակներ|T:Լեգենդներ|H:Պատմություն|S:Գիտություն|F:Փիլիսոփայություն|M:Դիցաբանություն|B:Գրքեր|A:Արվեստ|A:Մշակույթ
hyw|c:Ստորոգութիւն|l:Սէր|n:Վէպ|s:Պատմուածք|f:Փիլիսոփայութիւն|m:Դիցաբանութիւն|T:Հեքիաթներ|T:Վէպեր|H:Պատմութիւն|S:Գիտութիւն|F:Փիլիսոփայութիւն|M:Դիցաբանութիւն|B:Գիրքեր|A:Արուեստ|A:Մշակոյթ
ia|c:Categoria|p:Poesia|l:Amor|n:Romance|f:Philosophia|m:Mythologia|P:Poesia|T:Contos de fees|T:Romances|T:Fabulas|H:Historia|S:Scientia|F:Philosophia|M:Mythologia|B:Libros|A:Arte|A:Cultura
iba|f:Filosofi
id|c:Kategori|p:Puisi|l:Cinta|n:Novel|s:Cerita pendek|f:Filsafat|P:Sajak|P:Puisi|T:Cerita pendek|T:Dongeng|T:Novel|T:Fabel|T:Legenda|H:Sejarah|S:Ilmu|F:Filsafat|M:Mitologi|B:Buku|A:Seni|A:Budaya
ie|c:Categorie|p:Poesie|n:Roman|f:Filosofie|m:Mitologie|H:Historie|S:Scientie|F:Filosofie|M:Mitologie|B:Libres|A:Arte|A:Cultura
ig|c:Otú|p:Ábu|l:Ihunanya|f:Ákọ na Uche|H:Ákíkó mbu|S:Amamihe|M:Akụkọ ifo|A:Ǹkà
ilo|c:Kategoria|p:Dandaniw|l:Ayat|n:Nobela|f:Pilosopia|m:Mitolohia|P:Dandaniw|T:Dagiti nobela|H:Pakasaritaan|S:Siensia|F:Pilosopia|M:Mitolohia|B:Liblibro|A:Arte|A:Kultura
inh|c:ОагӀат|p:Оазарле|f:Философи|P:Оазарле|H:Тархьар|S:Ӏилма|F:Философи|B:Дешаргаш|A:Исбахьале|A:Культура
io|c:Kategorio|p:Poezio|l:Amo|n:Romano|s:Novelo|f:Filozofio|m:Mitologio|P:Poemi|P:Poezio|T:Feala rakonti|T:Romani|T:Fabli|T:Legendi|H:Historio|S:Cienci|F:Filozofio|M:Mitologio|B:Libri|A:Arti|A:Artaji|A:Kulturo
is|c:Flokkur|p:Ljóðlist|l:Ást|n:Skáldsaga|s:Smásaga|f:Heimspeki|m:Goðafræði|P:Ljóð|T:Smásögur|T:Ævintýri|T:Skáldsögur|T:Sagnir|H:Saga|S:Vísindi|F:Heimspeki|M:Goðafræði|B:Bækur|A:List|A:Menning
isv|c:Kategorija|p:Poezija|l:Ljubov|s:Povědka|f:Filozofija|m:Mitologija|T:Basnje|H:Historija|S:Nauka|F:Filozofija|M:Mitologija|B:Knigy|A:Kultura
it|c:Categoria|p:Poesia|l:Amore|n:Romanzo|s:Racconto|f:Filosofia|m:Mitologia|P:Componimenti poetici|P:Poesia|T:Racconti|T:Fiabe|T:Romanzi|T:Favole|T:Leggende|H:Storia|S:Scienza|F:Filosofia|M:Mitologia|B:Libro|A:Arte|A:Cultura
iu|c:Category|l:ᑕᑯᑦᓱᒍᓱᑉᐳᖅ|f:ᐃᓱᒪᓕᐅᕐᓂᖅ|H:ᖃᐅᔨᓴᕐᓂᖅ ᑎᑎᖅᑲᑎᒍᑦ ᖃᓄᐃᓕᐅᖅᑕᐅᖃᑦᑕᕐᓂᑯᓂᒃ|S:ᖃᐅᔨᓴᕐᓃᑦ
ja|c:Category|p:詩|l:愛|n:長編小説|s:短編小説|f:哲学|m:神話学|P:詩|T:短編小説|T:民話|T:寓話|T:伝説|H:歴史|S:科学|F:哲学|M:神話学|B:書物|A:芸術|A:文化
jam|c:Category|p:Puoychri|l:Lob|n:Navl|s:Shaat tuori|f:Filasafi|m:Mitaloji|H:Ischri|S:Sayans|F:Filasafi|A:Aat|A:Kolcha
jbo|c:klesi|p:pemci|l:prami|f:pijyske|P:pemci|T:ranmi|H:citri|S:saske|F:pijyske|B:cukta|A:finti larcu|A:larcu|A:kulnu
jv|c:Kategori|l:Tresna|n:Novèl|s:Carita cekak|f:Filsafat|m:Mitologi|P:Geguritan|T:Novèl|T:Legèndha|H:Sajarah|S:Èlmu|F:Filsafat|M:Mitologi|B:Buku|A:Kagunan|A:Budaya
ka|c:კატეგორია|p:პოეზია|l:სიყვარული|n:რომანი|s:მოთხრობა|f:ფილოსოფია|m:მითოლოგია|P:პოემები|P:პოეზია|T:მოთხრობები|T:ზღაპრები|T:რომანები|T:იგავ-არაკები|T:ლეგენდები|H:ისტორია|S:მეცნიერება|F:ფილოსოფია|M:მითოლოგია|B:წიგნები|A:ხელოვნება|A:კულტურა
kaa|c:Kategoriya|p:Poeziya|l:Muhabbat|f:Filosofiya|m:Mifologiya|P:Poeziya|H:Tariyx|F:Filosofiya|M:Mifologiya|B:Kitaplar|A:Kórkem óner|A:Mádeniyat
kab|c:Taggayt|n:Ungal|f:Tafelseft|T:Ungalen|H:Amezruy|S:Tussna|F:Tafelsuft|M:Tumgisent|A:Taẓuri|A:Idles
kbd|c:Категориэ|m:Мифологиэ|H:Тхыдэ|M:Мифологиэ|A:Културэ
kbp|c:Catégorie|p:Keɣa matʊ tɔm|f:Filozofii|H:Caanaʋ tɔm|S:Lɛɣtʋ|F:Filozofii
kcg|l:Cat|f:Lyenfilosofi
kg|c:Kalasi|S:Bizabu
ki|c:Category|p:Ũrebeta|l:Wendo|S:Thayathi
kk|c:Санат|p:Поэзия|l:Махаббат|n:Роман|s:Әңгіме|f:Философия|m:Мифология|P:Дастандар|P:Поэзия|T:Романдар|T:Аңыздар|H:Тарих|S:Ғылым|F:Философия|M:Мифология|B:Кітаптар|A:Өнер|A:Мәдениет
km|c:ចំណាត់ថ្នាក់ក្រុម|l:ស្នេហា|f:ទស្សនវិជ្ជា|P:កំណាព្យ|H:ប្រវត្តិសាស្ត្រ|S:វិទ្យាសាស្ត្រ|A:សិល្បៈ
kn|c:ವರ್ಗ|p:ಕವನ|l:ಪ್ರೀತಿ|n:ಕಾದಂಬರಿ|f:ತತ್ತ್ವಶಾಸ್ತ್ರ|m:ಪುರಾಣ|H:ಇತಿಹಾಸ|S:ವಿಜ್ಞಾನ|M:ಪುರಾಣ|B:ಪುಸ್ತಕಗಳು|A:ಕಲೆ|A:ಸಂಸ್ಕೃತಿ
knc|p:Poetry|l:Love|n:Novel|f:Philosophy|m:Mythology
ko|c:분류|p:시|l:사랑|n:장편 소설|s:단편 소설|f:철학|m:신화학|P:시|T:단편소설|T:민담|T:장편소설|T:우화|T:전설|H:역사|S:과학|F:철학|M:신화학|B:책|A:예술|A:미술|A:문화
koi|c:Категория|T:Сказкаэз|H:История|S:Тӧдмалан|M:Мифология|B:Небӧггез|A:Кужӧттэз|A:Культура
krc|c:Категория|p:Поэзия|m:Мифология|H:Тарих|S:Илму|F:Философия|M:Мифология|A:Санат|A:Культура
ks|p:شٲیِری|l:لول|n:ناول
ksh|c:Saachjrupp|l:Leevde|H:Historie|S:Weßßeschaff|B:Booch|A:Konst|A:Kultur
ku|c:Kategorî|p:Helbest|l:Evîn|n:Roman|s:Kurteçîrok|f:Felsefe|m:Mîtolojî|P:Helbest|T:Kurteçîrok|T:Çîrok|T:Roman|T:Efsane|H:Dîrok|S:Zanist|F:Felsefe|M:Mîtolojî|B:Pirtûk|A:Huner|A:Çand
kv|c:Категория|H:Важвылӧм|M:Мифология|B:Небӧгъяс|A:Серпасалун|A:Культура
kw|c:Klass|p:Bardhonieth|l:Kerensa|n:Romans|s:Hwedhel berr|f:Filosofieth|P:Bardhonieth|T:Hwedhlow berr|T:Romansow|T:Henhwedhlow|H:Istori|S:Skiens|F:Filosofieth|M:Mythologieth|B:Lyvrow|A:Art|A:Gonisogeth
ky|c:Категория|p:Поэзия|l:Сүйүү|n:Роман|s:Новелла|f:Философия|m:Мифология|P:Поэзия|H:Тарых|S:Илим|F:Философия|M:Мифология|B:Китептер|A:Көркөм өнөр|A:Маданият
la|c:Categoria|p:Poësis|l:Amor|n:Mythistoria|s:Narratiuncula|f:Philosophia|m:Mythologia|P:Poesis|T:Mythistoriae|T:Legenda|H:Historia|S:Scientia|F:Philosophia|M:Mythologia|B:Libri|A:Ars|A:Cultura
lad|c:Kateggoría|p:Poeziya|s:Konseja|f:Filosofia|m:Mitolojiya|H:Istorya|S:Sensias|F:Filosofiya|M:Mitolojiya|B:Livros|A:Arte|A:Kultura
lb|c:Kategorie|l:Léift|n:Roman|f:Philosophie|m:Mythologie|T:Märercher|T:Romaner|T:Fabelen|H:Geschicht|S:Wëssenschaft|F:Philosophie|M:Mythologie|B:Bicher|A:Konscht|A:Kultur
lbe|c:Категория|P:Поэзия|H:Тарих|S:Элму
lez|c:Категория|l:КӀанивал|f:Философия|m:Мифологи|H:Тарих|S:Илим|F:Философия|A:Харусенят|A:Меденият
lfn|c:Categoria|p:Poesia|f:Filosofia|m:Mitolojia|P:Poesia|T:Fables|T:Lejendas|H:Istoria|S:Siensa|F:Filosofia|M:Mitolojia|B:Libros|A:Arte|A:Cultur
lg|c:Category|S:Okumanya
li|c:Categorie|p:Poëzie|l:Leefde|n:Roman|f:Filosofie|m:Mythologie|P:Dichkuns|T:Roman|H:Historie|S:Weitesjap|F:Filosofie|M:Mythologie|A:Kuns|A:Cultuur
lij|c:Categorîa|p:Poexia|l:Amô|f:Filozofîa|m:Mitologia|P:Poexie|P:Poexia|T:Föe|H:Stöia|S:Scénsa|F:Filozofîa|M:Mitologia|A:Àrte
lld|c:Categoria|p:Poejia|n:Roman|f:Filosofia|T:Pitla Stories|H:Storia|S:Sciënza|F:Filosofia|B:Liber|A:Ert|A:Cultura
lmo|c:Categoria|p:Puesia|l:Amor|n:Romanz|f:Filusufia|m:Mitologia|P:Poesia|T:Cunt|T:Romanz|T:Legende|H:Storia|S:Scenza|M:Mitologia|B:Liber|A:Art|A:Coltura
ln|c:Catégorie|l:Bolingo|H:Historia|S:Mambí|B:Búku|A:Ntɔ́ki
lo|c:ໝວດ|p:ກາບກອນ|l:ຄວາມຮັກ|f:ປັດຊະຍາ|H:ປະຫວັດສາດ|S:ສາດ|B:ປຶ້ມ|A:ສິລະປະ|A:ວັດທະນະທຳ
lt|c:Kategorija|p:Poezija|l:Meilė|n:Romanas|s:Apsakymas|f:Filosofija|m:Mitologija|P:Poezija|T:Pasakos|T:Romanai|T:Legendos|H:Istorija|S:Mokslas|F:Filosofija|M:Mitologija|B:Knygos|A:Menas|A:Kultūra
ltg|c:Kategoreja|m:Mitologeja|P:Ailis|H:Viesture|S:Zineiba|F:Filosofeja|M:Mitologeja|B:Gruomotys|A:Muoksla|A:Kultura
lv|c:Kategorija|p:Dzeja|l:Mīlestība|n:Romāns|s:Stāsts|f:Filozofija|m:Mitoloģija|P:Dzejoļi|P:Dzeja|T:Pasakas|T:Romāni|T:Leģendas|H:Vēsture|S:Zinātne|F:Filozofija|M:Mitoloģija|B:Grāmatas|A:Māksla|A:Kultūra
mad|c:Bhângsa|p:Puisi|l:Trèsna|f:Filsafat|H:Sajhârâ|S:Èlmo|F:Filsafat|B:Buku|A:Kabhângkèdhân|A:Bhudhâjâ
mag|c:श्रेणी|p:काव्य|f:दर्शन|m:मिथकशास्त्र|P:कविता|P:काव्य|H:इतिहास|S:विज्ञान|F:दर्शन|M:पौराणिक कथा|B:पुस्तक|A:कला|A:संस्कृति
mai|c:श्रेणी|p:काव्य|f:दर्शनशास्त्र|m:मिथकशास्‍त्र|P:काव्य|H:इतिहास|S:विज्ञान|F:दर्शन|A:संस्कृति
map-bms|c:Kategori|s:Cerita pendek|T:Dongeng|H:Sejarah|S:Ilmu|A:Seni|A:Budaya
mdf|c:Категорие|p:Валморамась|s:Азкссь|m:Мифологиясь|P:Валморамась|T:Азкст|H:Историясь|S:Тонадома|F:Смузьшинь содама|M:Мифологиясь|B:Кинигатне|A:Сетеньсь|A:Культурась
mg|c:Sokajy|p:Pôezia|l:Fitiavana|n:Tantara lava|f:Filôzôfia|m:Haifedrà|H:Tantara|S:Siansa|F:Filôzôfia|B:Boky|A:Kanto|A:Kolontsaina
mhr|c:Категорий|p:Мурпаша|f:Философий|P:Мурпаша|H:Эртымгорно|S:Шанче|F:Философий|B:Книга|A:Сымыктыш|A:Тӱвыра
mi|c:Category|S:Pūtaiao|B:Pukapuka|A:Toi
min|c:Kategori|s:Carito pendek|f:Filsafat|H:Sijarah|S:Sains|A:Seni
mk|c:Категорија|p:Поезија|l:Љубов|n:Роман|s:Расказ|f:Филозофија|m:Митологија|P:Поеми|P:Поезија|T:Сказни|T:Романи|T:Легенди|H:Историја|S:Наука|F:Филозофија|M:Митологија|B:Книги|A:Уметност|A:Култура
ml|c:വർഗ്ഗം|p:കവിത|l:സ്നേഹം|n:നോവൽ|s:ചെറുകഥ|f:തത്ത്വശാസ്ത്രം|m:പൗരാണികശാസ്ത്രം|P:കവിതകൾ|P:കവിത|T:ചെറുകഥ|T:നാടോടിക്കഥകൾ|T:നോവലുകൾ|T:പുരാവൃത്തം|H:ചരിത്രം|S:ശാസ്ത്രം|F:തത്ത്വശാസ്ത്രം|M:പുരാവൃത്തവിജ്ഞാനം|B:ഗ്രന്ഥങ്ങൾ|A:കല|A:സംസ്കാരം
mn|c:Ангилал|p:Шүлэг|l:Хайр|n:Роман|f:Гүн ухаан|m:Домог үлгэр|P:Шүлэг|P:Яруу найраг|T:Богино өгүүллэг|T:Үлгэр|T:Роман|T:Ёгт үлгэр|H:Түүх|S:Шинжлэх ухаан|F:Гүн ухаан|M:Үлгэр домог судлал|B:Ном|A:Урлаг|A:Соёл
mni|p:ꯁꯩꯔꯦꯡ ꯑꯣꯏꯕ|n:ꯋꯥꯔꯤ-ꯂꯤꯁꯥꯡ|f:ꯋꯥꯡꯎꯂꯣꯟ|m:ꯃꯤ ꯂꯥꯏ ꯇꯤꯟꯒꯤ ꯋꯥꯔꯤ
mnw|c:ကဏ္ဍ|p:ကဗျ|l:ဆာန်|s:ဝတ္ထုဇမၠေအ်|f:ဒဿနိကဗေဒ|P:ကဗျ|T:ပုံအဂီုဂမၠိုင်|H:ဝင်|S:သိပ္ပံ|F:ဒဿန|A:အနုသုခုမ|A:ပါန်ကွတ်|A:ယေန်သၞာင်
mr|c:वर्ग|p:कविता|l:प्रेम|n:कादंबरी|s:लघुकथा|f:तत्त्वज्ञान|T:कादंबऱ्या|T:दंतकथा|T:आख्यायिका|H:इतिहास|S:विज्ञान|F:तत्त्वज्ञान|B:पुस्तके|A:कला|A:संस्कृती
mrj|c:Категори|T:Романвлӓ|H:Истори|B:Книгӓвлӓ|A:Культура
ms|c:Kategori|p:Puisi|l:Cinta|n:Novel|s:Cerpen|f:Falsafah|m:Mitologi|P:Puisi|T:Cerpen|T:Cerita dongeng|T:Novel|T:Legenda|H:Sejarah|S:Sains|F:Falsafah|M:Mitologi|B:Buku|A:Seni|A:Budaya
mt|c:Kategorija|p:Poeżija|l:Imħabba|f:Filosofija|P:Poeżija|H:Storja|S:Xjenza|F:Filosofija|M:Mitoloġija|B:Kotba|A:Arti|A:Kultura
mwl|c:Catadorie|l:Amor|n:Remanse|f:Filosofie|m:Mitologie|P:Poesie|T:Lhiendas|H:Stória|S:Ciéncia|F:Filosofie|M:Mitologie|B:Lhibros|A:Arte|A:Cultura
my|c:ကဏ္ဍ|l:အချစ်|n:ဝတ္ထု|s:ဝတ္ထုတို|f:ဒဿနိကဗေဒ|P:ကဗျာ|T:ဝတ္ထုတိုများ|T:ဝတ္ထုများ|T:ပုံပြင်များ|T:ဒဏ္ဍာရီများ|H:သမိုင်း|S:သိပ္ပံ|F:ဒဿနိကဗေဒ|M:ဒဏ္ဍာရီ|B:စာအုပ်များ|A:အနုပညာ|A:ယဉ်ကျေးမှု
myv|c:Категория|n:Инеёвкс|s:Ёвтнема|f:Эрямо койтнень содамо|P:Ёжоневтема|T:Ёвтнемат|H:История|S:Тона|F:Эрямо койтнень содамо|M:Мифология|A:Колчи|A:Культура
mzn|c:رج|l:ایشکا|n:رمان|f:فلسفه|H:تاریخ|S:دانش|F:فلسفه|B:کیتاب|A:هنر|A:فرهنگ
nah|c:Neneuhcāyōtl|l:Tlazohtiliztli|H:Huehcauhticayotl|S:Tlamatiliztli|A:Tequichihualiztli|A:Tequinemiliztli
nap|c:Categurìa|m:Mitologgia|P:Puesia|T:Rumanze|H:Storia|S:Scienzia|F:Filosefia|M:Mitologgia|B:Libbre|A:Arte|A:Cultura
nds|c:Kategorie|p:Poesie|l:Leevde|n:Roman|f:Philosophie|m:Mythologie|P:Poesie|T:Märken|T:Roman|H:Historie|S:Wetenschop|F:Philosophie|M:Mythologie|B:Book|A:Kunst|A:Kultur
nds-nl|c:Kategorie|p:Dichtkünst|l:Leevde|n:Roman|f:Filesefie|P:Dichtkeunst|T:Sprokien|H:Geschiedenis|S:Wetenschop|F:Filosofie|M:Mythologie|B:Book|A:Keunst|A:Kultuur
ne|c:श्रेणी|p:कविता|l:प्रेम|n:उपन्यास|s:लघुकथा|f:दर्शन|P:कविता|P:काव्य|T:लघुकथाहरू|T:उपन्यासहरू|H:इतिहास|S:विज्ञान|F:दर्शन|B:पुस्तकहरू|A:कला|A:संस्कृति
new|c:पुचः|p:चिनाखँ|l:मतिना|n:उपन्यास|f:दर्शनशास्त्र|H:इतिहास|A:कला|A:संस्कृति
nia|c:Kategori|l:Fa'omasi|f:Filosofi|H:Hikaya|F:Filosofi
nl|c:Categorie|p:Poëzie|l:Liefde|n:Roman|s:Kort verhaal|f:Filosofie|m:Mythologie|P:Gedicht|P:Dichtkunst|T:Kort verhaal|T:Sprookje|T:Roman|T:Legende|H:Geschiedenis|S:Wetenschap|F:Filosofie|M:Mythologie|B:Boek|A:Kunst|A:Cultuur
nn|c:Kategori|p:Dikt|l:Kjærleik|n:Roman|s:Novelle|f:Filosofi|m:Mytologi|P:Dikt|P:Dikting|T:Eventyr|T:Romanar|T:Fablar|T:Legender|H:Historie|S:Vitskap|F:Filosofi|M:Mytologi|B:Bøker|A:Kunst|A:Kultur
no|c:Kategori|p:Poesi|l:Kjærlighet|n:Roman|s:Novelle|f:Filosofi|m:Mytologi|P:Dikt|P:Lyrikk|T:Eventyr|T:Romaner|T:Fabler|T:Legender|H:Historie|S:Vitenskap|F:Filosofi|M:Mytologi|B:Bøker|A:Kunst|A:Kultur
nov|c:Category|f:Filosofia|m:Mitologia|H:Historie|S:Sienties|F:Filosofia|M:Mitologia|A:Artes|A:Kulture
nqo|c:ߦߌߟߡߊ|n:ߞߊ߲߬ߝߐ|f:ߥߘߋ߬ߥߘߋ߬ߟߌ|S:ߟߐ߲ߞߏ|F:ߥߘߋ߬ߥߘߋ߬ߟߌ|B:ߞߊ߬ߝߊ
nr|c:Mkhakha|l:Ithando|A:Ubukghwari
nrm|c:Catégorie|p:Pouésie|f:Philosophie|m:Mythologie|H:Histouaithe|S:Scienches|F:Philosophie|A:Arts
nso|c:Setensele|S:Thutamahlale
nv|c:Tʼááłáhági átʼéego|H:Nátʼą́ą́ʼ náháneʼ|S:Naʼalkaah|B:Naaltsoos
oc|c:Categoria|p:Poesia|l:Amor|n:Roman|f:Filosofia|m:Mitologia|P:Poesia|T:Roman|T:Legenda|H:Istòria|S:Sciéncias|F:Filosofia|M:Mitologia|B:Libre|A:Art|A:Cultura
olo|c:Kategourii|p:Runohus|n:Romuanu|f:Filosoufii|m:Mifolougii|H:Histourii|S:Tiedo|F:Filosoufii|A:Kul'tuuru
om|c:Category|p:Walaloo|f:Marraaga|H:Seenaa|S:Saayinsii|A:Aartii
or|c:ଶ୍ରେଣୀ|p:କାବ୍ୟ|l:ପ୍ରେମ|H:ଇତିହାସ|S:ବିଜ୍ଞାନ
os|c:Категори|p:Поэзи|m:Мифологи|P:Поэзи|H:Истори|S:Зонад|M:Мифологи|B:Чингуытæ|A:Аивад|A:Культурæ
pa|c:ਸ਼੍ਰੇਣੀ|p:ਕਵਿਤਾ|l:ਪਿਆਰ|n:ਨਾਵਲ|s:ਨਿੱਕੀ ਕਹਾਣੀ|f:ਦਰਸ਼ਨ|m:ਮਿੱਥ ਵਿਗਿਆਨ|T:ਨਿੱਕੀਆਂ ਕਹਾਣੀਆਂ|T:ਜਨੌਰ ਕਹਾਣੀਆਂ|H:ਇਤਿਹਾਸ|S:ਵਿਗਿਆਨ|F:ਦਰਸ਼ਨ|M:ਮਿਥਿਹਾਸ|B:ਕਿਤਾਬਾਂ|A:ਕਲਾਵਾਂ|A:ਸੱਭਿਆਚਾਰ
pag|f:Filosofiya
pam|c:Category|p:Kawatásan|P:Kawatasan|H:Amlat|S:Kabiasnan|F:Filosofía|A:Kalalangan|A:Kalinangan
pap|c:Kategoria|p:Poesia|f:Filosofia|H:Historia|S:Siencia|F:Filosofia|A:Arte|A:Kultura
pcd|c:Catégorie|p:Poésie|l:Anmour|f:Filosofie|P:Poinme|P:Poésie|T:Contes|T:Roman|T:Légindes|H:Histoère|F:Filosofie|B:Live|A:Arts|A:Cultchure
pdc|c:Abdeeling|H:Gschicht|S:Wisseschaft|B:Bicher
pfl|c:Sachgrubb|f:Philosophie|H:Gschichd|S:Wisseschafd|F:Philosophie|A:Kuldur
pl|c:Kategoria|p:Poezja|l:Miłość|n:Powieść|s:Opowiadanie|f:Filozofia|m:Mitologia|P:Utwory poetyckie|P:Poezja|T:Opowiadania|T:Baśnie|T:Powieści|T:Bajki|T:Legendy|H:Historia|S:Nauka|F:Filozofia|M:Mitologia|B:Książki|A:Sztuka|A:Kultura
pms|c:Categorìa|p:Poesìa|l:Amor|n:Romanz|f:Filosofìa|m:Mitologìa|H:Stòria|S:Siense|F:Filosofìa|M:Mitologìa|A:Cultura
pnb|c:گٹھ|p:شاعری|l:محبت|n:ناول|s:نِکی کہاݨی|f:فلاسفی|m:علم الاساطیر|P:شاعری|T:نِکیاں کہاݨیاں|T:پری کہاݨیاں|T:ناول|T:حکایات|T:لیجنڈ|H:تریخ|S:سائنس|F:فلاسفی|B:کتاباں|A:آرٹ|A:ثقافت
pnt|c:Κατηγορίαν|p:Ποιητικήν|f:Φιλοσοφία|P:Ποιητικήν|H:Ιστορίαν|S:Επιστήμην|F:Φιλοσοφία|A:Τέχνες|A:Πολιτισμόν
ps|c:وېشنيزه|p:شعر|l:مينه|n:ناول|s:لنډه کيسه|f:فلسفه|H:پېښليک|F:فلسفه|A:هڅوب
pt|c:Categoria|p:Poesia|l:Amor|n:Romance|s:Conto|f:Filosofia|m:Mitologia|P:Poemas|P:Poesia|T:Contos|T:Contos de fadas|T:Romances|T:Fábulas|T:Lendas|H:História|S:Ciência|F:Filosofia|M:Mitologia|B:Livros|A:Arte|A:Cultura
qu|c:Katiguriya|p:Harawi|l:Khuyay|n:Kawsay rikch'a|s:Willarina|f:Yachay wayllukuy|P:Harawi|H:Wiñay kawsay|S:Yachay|F:Llup'ina|A:Kapchiy|A:Tarpuy yachay
rki|c:ကဏ္ဍ|n:ဝထု|s:ဇာတ်လမ်းတို|f:ဖီလိုဆိုဖီ|P:ကဗျာ|H:သမိုင်း|S:သိပ္ပံ|F:ဖီလိုဆိုဖီ|A:အနုပညာ|A:ယဉ်ကျေးမှု
rm|c:Categoria|f:Filosofia|P:Poesias|T:Paraulas|T:Romans|H:Istorgia|S:Scienzas|F:Filosofia|M:Mitologia|A:Arts|A:Cultura
rmy|c:Shopni|S:Janglipen
rn|c:Umuce|S:Ubumenyi
ro|c:Categorie|p:Poezie|l:Dragoste|n:Roman|s:Povestire|f:Filosofie|m:Mitologie|P:Poeme|P:Poezie|T:Povestiri|T:Basme|T:Romane|T:Fabule|T:Legende|H:Istorie|S:Știință|F:Filozofie|M:Mitologie|B:Cărți|A:Arte|A:Artă|A:Cultură
roa-rup|c:Categorie|f:Filosofia|m:Mythologhie|P:Poezie|H:Istorie|S:Științi|F:Filosofie|A:Artã|A:Culturã
roa-tara|c:Categoria|H:Storie|S:Sciènze|F:Felosofije|A:Arte|A:Culture
rsk|c:Катеґория|H:История|S:Наука|F:Филозофия|A:Уметносц|A:Култура
ru|c:Категория|p:Поэзия|l:Любовь|n:Роман|s:Рассказ|f:Философия|m:Мифология|P:Стихотворения|P:Поэзия|L:Стихотворения о любви|T:Рассказы|T:Сказки|T:Романы|T:Басни|T:Легенды|H:История|S:Наука|F:Философия|M:Мифология|B:Книги|A:Искусство|A:Культура
rue|c:Катеґорія|p:Поезія|l:Любов|n:Роман|s:Повѣданя|f:Філозофія|m:Міфолоґія|P:Поезія|H:Історія|S:Наука|F:Філозофія|M:Мифология|A:Уменя|A:Култура
rw|c:Ikiciro|p:Umuvugo|l:Urukundo|f:Filozofi|P:Imivugo|F:Filozofi|A:Ubugeni|A:Umuco
sa|c:वर्गः|p:काव्यम्|f:तत्त्वज्ञानम्|m:मिथकशास्त्रम्|H:इतिहासः|S:विज्ञानम्|F:दर्शनशास्त्रम्|B:पुस्तकानि|A:कलाः|A:संस्कृतिः
sah|c:Категория|l:Таптал|n:Арамаан|s:Кэпсээн|f:Философия|m:Митология|H:История|S:Үөрэх|F:Философия|A:Искусство|A:Дьоҕур|A:Култуура
sat|p:ᱚᱱᱚᱬᱦᱮᱸ|l:ᱫᱩᱞᱟᱹᱲ|n:ᱜᱟᱢᱟᱢ
sc|c:Categoria|l:Amore|f:Filosofia|T:Romanzos|H:Istòria|S:Sièntzias|F:Filosofia|M:Mitologia|A:Artes|A:Cultura
scn|c:Catigurìa|l:Amuri|n:Rumanzu|s:Nutizzia|f:Filusufìa|m:Mituluggìa|P:Puisìa|T:Rumanzi|T:Fàula|H:Storia|S:Scienzi|F:Filusufìa|M:Mituluggìa|B:Libbra|A:Arti|A:Cultura
sco|c:Category|p:Poetry|n:Novelle|f:Philosophy|m:Meethologie|P:Poems|P:Poetry|T:Novelles|T:Leegends|H:History|S:Science|F:Philosophy|M:Meethologie|B:Beuks|A:Airts|A:Airt|A:Cultur
sd|c:زمرو|p:شاعري|l:محبت|n:ناول|s:آکاڻي|f:فلسفو|m:ڏند ڪٿا|P:شاعري|T:ناول|H:تاريخ|S:سائنس|F:فلسفو|B:ڪتاب|A:فن|A:ثقافت
se|c:Kategoriija|s:Novealla|f:Filosofiija|T:Noveallat|H:Historjá|S:Dieđa|F:Filosofiija|B:Girjjit|A:Dáidda|A:Kultuvra
sg|c:Catégorie|f:Sêndândarä|S:Sêndâ
sh|c:Kategorija|p:Poezija|l:Ljubav|n:Roman|s:Pripovijetka|f:Filozofija|m:Mitologija|P:Poezija|T:Priče|T:Bajke|T:Romani|T:Basne|T:Legende|H:Historija|S:Nauka|F:Filozofija|M:Mitologija|B:Knjige|A:Umjetnost|A:Kultura
shi|c:Taggayt|p:Asfsy n usfru|f:Taflsuft|H:Amzruy|S:Tamassant|F:Taflsuft|A:Taẓuṛi|A:Tadlsa
shn|c:ပိူင်ထၢၼ်ႈ|H:ပိုၼ်း|S:ပၢႆးသၢႆႈ|A:ပၢႆးမွၼ်း|A:ၽိင်ႈငႄႈ
si|c:ප්‍රවර්ගය|p:කාව්‍යය|l:ආදරය|n:නවකතා|s:කෙටිකතා|f:දර්ශනය|m:පුරාණෝක්ති|P:කාව්‍ය කලාව|T:කෙටිකතා|T:නවකතා|T:උපමාකතා|H:ඉතිහාසය|S:නවීන විද්‍යාව|F:දර්ශනය|M:Mythology|B:පොත්|A:කලා ක්‍ෂේත්‍රය|A:කලාව|A:සංස්කෘතිය
simple|c:Category|p:Poetry|l:Love|n:Novel|s:Short story|f:Philosophy|m:Mythology|P:Poems|P:Poetry|T:Short stories|T:Fairy tales|T:Novels|T:Fables|T:Legends|H:History|S:Science|F:Philosophy|M:Mythology|B:Books|A:The arts|A:Art|A:Culture
sk|c:Kategória|p:Poézia|l:Láska|n:Román|s:Poviedka|f:Filozofia|m:Mytológia|P:Básne|P:Poézia|T:Poviedky|T:Rozprávky|T:Romány|T:Legendy|H:História|S:Veda|F:Filozofia|M:Mytológia|B:Knihy|A:Umenie|A:Kultúra
skr|c:ونکی|f:فلسفہ|m:مائتھولوجی|S:سائنس
sl|c:Kategorija|p:Pesništvo|l:Ljubezen|n:Roman|s:Kratka zgodba|f:Filozofija|m:Mitologija|P:Pesništvo|T:Kratke zgodbe|T:Pravljice|T:Romani|T:Basni|T:Legende|H:Zgodovina|S:Znanost|F:Filozofija|M:Mitologija|B:Knjige|A:Umetnost|A:Kultura
sm|c:Category|S:Saienisi|A:Faatufugaga
smn|c:Luokka|l:Rähisvuotâ|s:Nooveel|P:Tihtâvuotâ|H:Historjá|S:Tiettuuh|F:Filosofia|M:Mytologia|B:Kirjeh|A:Taaiđâ|A:Kulttuur
sn|c:Category|l:Rudo|f:Ugondamano|m:Ruambangano|S:Science|A:Useza|A:Tsika
so|c:Category|p:Gabay|l:Jacayl|f:Murtimaal|P:Gabayada|H:Taariikh|S:Saynis|F:Filasoofiyada|M:Mutolojiyada|B:Buugta|A:Fan|A:Dhaqan
sq|c:Kategoria|p:Poezia|l:Dashuria|n:Romani|s:Tregimi i shkurtër|f:Filozofia|m:Mitologjia|P:Poezi|T:Përralla|T:Romane|T:Legjenda|H:Histori|S:Shkencë|F:Filozofi|M:Mitologji|B:Libra|A:Arte|A:Art|A:Kulturë
sr|c:Категорија|p:Поезија|l:Љубав|n:Роман|s:Приповетка|f:Филозофија|m:Митологија|P:Поезија|L:Љубавне песме|T:Приповетке|T:Бајке|T:Романи|T:Басне|T:Легенде|H:Историја|S:Наука|F:Филозофија|M:Митологија|B:Књиге|A:Уметност|A:Култура
srn|c:Guru|f:Sabi fu denki|H:Stori|S:Sabi|F:Sabi fu denki|A:Art|A:Kultur
ss|c:Umkhakha|p:Bunkondlo|l:Lutsandvo|H:Umlandvo|S:Isayensi|B:Tíncwâdzi|A:Inhlonipho
st|c:Category|f:Filosofi|S:Sayense|F:Filosofi
stq|c:Kategorie|p:Dichtenge|f:Philosophie|m:Mythologie|P:Dichtenge|H:Geskichte|S:Wietenskup|F:Philosophie|M:Mythologie|B:Bouk|A:Kunst|A:Kultuur
su|c:Kategori|p:Puisi|n:Novel|s:Carita pondok|f:Filsafat|T:Novel|H:Sajarah|S:Élmu|F:Filsafat|M:Mitologi|B:Buku|A:Seni|A:Budaya
sv|c:Kategori|p:Poesi|l:Kärlek|n:Roman|s:Novell|f:Filosofi|m:Mytologi|P:Dikter|P:Poesi|T:Novell|T:Sagor|T:Romaner|T:Fabler|T:Legender|H:Historia|S:Vetenskap|F:Filosofi|M:Mytologi|B:Böcker|A:Konst|A:Kultur
sw|c:Jamii|p:Ushairi|l:Pendo|n:Riwaya|s:Hekaya|f:Falsafa|m:Elimu ya visasili|T:Hadithi|H:Historia|S:Sayansi|F:Falsafa|M:Mitholojia|B:Vitabu|A:Sanaa|A:Utamaduni
syl|c:ꠇꠦꠐꠣꠉꠞꠤ|H:ꠁꠔꠤꠀꠡ
szl|c:Kategoryjo|P:Poezyjo|T:Baśńe|T:Powjarki|H:Historyjo|S:Nauka|F:Filozofijo|M:Mitologijo|A:Kůnszt|A:Kultura
szy|c:kakuniza|T:kungku|H:likisi|S:kagak|A:lalangawan
ta|c:பகுப்பு|p:கவிதை|l:அன்பு|n:புதினம்|s:சிறுகதை|f:மெய்யியல்|m:தொன்மவியல்|P:கவிதை|T:சிறுகதைகள்|T:விசித்திரக் கதைகள்|T:புதினங்கள்|T:நீதிக்கதைகள்|H:வரலாறு|S:அறிவியல்|F:மெய்யியல்|M:தொன்மவியல்|B:நூல்கள்|A:கலைகள்|A:பண்பாடு
tcy|c:ವರ್ಗೊ|S:ವಿಜ್ಞಾನ
te|c:వర్గం|p:కవిత్వం|l:ప్రేమ|n:నవలా సాహిత్యము|s:తెలుగు కథ|f:తత్వం|P:కవిత్వం|T:లెజెండ్స్|H:చరిత్ర|F:తత్వశాస్త్రం|B:పుస్తకాలు|A:కళలు|A:సంస్కృతి
tet|c:Kategoria|f:Filisofia|H:Istória|S:Siénsia|A:Kultura
tg|c:Гурӯҳ|p:Назм|l:Ишқ|n:Роман|f:Фалсафа|m:Устурашиносӣ|P:Шеър|T:Афсонаҳо|T:Романҳо|H:Таърих|S:Илм|F:Фалсафа|M:Асотир|B:Китобҳо|A:Санъат|A:Фарҳанг
th|c:หมวดหมู่|p:กวีนิพนธ์|l:ความรัก|n:นวนิยาย|s:เรื่องสั้น|f:ปรัชญา|m:ปรัมปราวิทยา|P:กวีนิพนธ์|T:เรื่องสั้น|T:เทพนิยาย|T:นวนิยาย|T:นิทานอุทาหรณ์|T:ตำนาน|H:ประวัติศาสตร์|S:วิทยาศาสตร์|F:ปรัชญา|M:ปรัมปราวิทยา|B:หนังสือ|A:ศิลปกรรม|A:ศิลปะ|A:วัฒนธรรม
ti|f:ፍልስፍና
tk|c:Kategoriýa|l:Söýgi|f:Filosofiýa|H:Taryh|S:Ylym|F:Filosofiýa|B:Kitaplar|A:Sungat|A:Medeniýet
tl|c:Kategorya|p:Panulaan|l:Pag-ibig|n:Nobela|s:Maikling kuwento|f:Pilosopiya|m:Mitolohiya|P:Mga tula|P:Panulaan|T:Maikling kuwento|T:Kuwentong bibit|T:Nobela|T:Mga pabula|T:Alamat|H:Kasaysayan|S:Agham|F:Pilosopiya|M:Mitolohiya|B:Aklat|A:Mga sining|A:Sining|A:Kultura
tly|c:Kategorijə|s:Hikojə|f:Fəlsəfə|m:Mifologijə|H:Taryx|S:Elm|F:Fəlsəfə|M:Mifologijə|A:Nəčiməsənət|A:Mədənijət
tn|p:Poko
to|c:Category|H:Hisitōlia|S:Saienisi|A:Āti
tok|c:kulupu|l:olin|f:sona nasin|H:tenpo pini
tpi|c:Grup|f:Pilosopi|H:Histori|S:Saiens|F:Pilosopi
tr|c:Kategori|p:Şiir|l:Aşk|n:Roman|s:Hikâye|f:Felsefe|m:Mitoloji|P:Şiirler|P:Şiir|L:Aşk şiirleri|T:Hikâyeler|T:Masallar|T:Romanlar|T:Fabllar|T:Efsaneler|H:Tarih|S:Bilim|F:Felsefe|M:Mitoloji|B:Kitaplar|A:Sanat|A:Sanatlar|A:Kültür
ts|c:Category|p:VUTLHOKOVETSERI|l:Rirhandzu|f:Ntivo-vuhleketi|H:History|S:Sayensi|A:Vutshila|A:Ndhzavuko
tt|c:Төркем|p:Шигърият|l:Сөю|n:Роман|f:Фәлсәфә|m:Мифология|P:Шигърият|T:Әкиятләр|T:Романнар|T:Риваятьләр|H:Тарих|S:Фән|F:Фәлсәфә|M:Мифология|B:Китаплар|A:Сәнгать|A:Мәдәният
tum|c:Category|S:Vyazeru zapatali
tw|l:Ɔdɔ
tyv|c:Аңгылал|l:Ынакшыл|f:Философия|H:Төөгү|F:Философия|A:Уран чүүл|A:Культура
udm|c:Категория|T:Выжыкылъёс|H:История|S:Наука|M:Мифологи|A:Устолык|A:Культура
ug|c:تۈر|p:شېئىر|l:مۇھاببەت|f:پەلسەپە|P:شېئىرلار|T:رومانلار|H:تارىخ|F:پەلسەپە|B:كىتابلار|A:سەنئەت|A:مەدەنىيەت
uk|c:Категорія|p:Поезія|l:Любов|n:Роман|s:Оповідання|f:Філософія|m:Міфологія|P:Вірші|P:Поезія|T:Оповідання|T:Казки|T:Романи|T:Байки|T:Легенди|H:Історія|S:Наука|F:Філософія|M:Міфологія|B:Книги|A:Мистецтво|A:Художнє мистецтво|A:Культура
ur|c:زمرہ|p:شاعری|l:محبت|n:ناول|s:مختصر افسانہ|f:فلسفہ|m:علم الاساطیر|P:نظمیں|P:شاعری|T:مختصر افسانے|T:پریوں کی کہانیاں|T:ناول|T:حکایات|T:افسانہ|H:تاریخ|S:سائنس|F:فلسفہ|M:علم الاساطیر|B:کتب|A:فنیات|A:فن|A:ثقافت
uz|c:Turkum|p:Sheʼriyat|l:Sevgi|n:Roman|f:Falsafa|m:Mifologiya|P:Sheʼrlar|P:Sheʼriyat|T:Ertaklar|T:Romanlar|T:Masallar|H:Tarix|S:Fan|F:Falsafa|M:Mifologiya|B:Kitoblar|A:Sanʼat|A:Madaniyat
ve|c:Category|S:Saintsi
vec|c:Categoria|p:Poezia|f:Fiłozofia|m:Mitołozia|P:Poexia|T:Romanzi|H:Istoria|S:Siensa|F:Fiłoxofia|M:Mitołoxia|B:Libri|A:Arte|A:Cultura
vep|c:Kategorii|p:Runoišt|l:Armastuz|f:Filosofii|m:Mifologii|P:Runoišt|T:Sanutesed|T:Romanad|T:Legendad|H:Istorii|S:Tedo|F:Filosofii|M:Mifologii|B:Kirjad|A:Čomamahtod|A:Čomamaht|A:Kul'tur
vi|c:Thể loại|p:Thơ|l:Tình yêu|n:Tiểu thuyết|s:Truyện ngắn|f:Triết học|m:Thần thoại học|P:Thơ|P:Thơ ca|L:Thơ tình|T:Truyện ngắn|T:Truyện cổ tích|T:Tiểu thuyết|T:Truyện ngụ ngôn|T:Truyền thuyết|H:Lịch sử|S:Khoa học|F:Triết học|M:Thần thoại|B:Sách|A:Nghệ thuật|A:Mỹ thuật|A:Văn hóa
vls|c:Categorie|p:Dichtkunste|P:Gedicht|P:Dichtkunste|T:Legende|H:Geschiedenisse|S:Weetnschap|F:Filosofie|M:Mythologie|B:Boek|A:Kunste|A:Cultuur
vo|c:Klad|p:Poedav|f:Filosop|P:Poedav|H:Jenav|S:Nolavs|F:Filosop|M:Miteodav|B:Buks|A:Lekans|A:Kuliv
wa|c:Categoreye|p:Powezeye|l:Amour|n:Roman|f:Filozofeye|P:Rilomés powinmes|P:Powezeye|T:Pitits romans|T:Floricontes|T:Romans|T:Fåves do vî vî tins|H:Istwere|S:Syinces|F:Filozofeye|M:Mitolodjeyes|B:Lives|A:Årts|A:Tuzance
war|c:Kaarangay|p:Siday|l:Higugma|n:Nobela|s:Haglipot nga susumaton|f:Filosofiya|m:Mitolohiya|P:Siday|H:Kasaysayan|S:Syensya|F:Pilosopiya|M:Mitolohiya|A:Arte|A:Kultura
wo|c:Wàll|f:Xeltu|H:Taariix|S:Xam-xam|F:Xeltu|A:Fànn
wuu|c:Category|p:诗|l:爱|n:长篇小说|s:短篇小说|f:哲學|m:神话学|H:历史|S:科学|F:哲学|B:书|A:艺术|A:文化
xh|c:Uluhlu|l:Uthando|f:Ifilosofi|H:Imbali|S:Inzululwazi|F:Filosofi|B:Iincwadi
xmf|c:კატეგორია|p:პოეზია|l:ჸოროფა|n:რომანი|f:ფილოსოფია|m:მითოლოგია|P:პოეზია|T:თხობელუეფი|T:რომანეფი|T:ლეგენდეფი|H:ისტორია|S:მენცარობა|F:ფილოსოფია|M:მითოლოგია|A:ხელუანობა|A:კულტურა
yi|c:קאַטעגאָריע|p:דיכטונג|l:ליבע|n:ראמאן|s:קורצע דערציילונג|f:פילאסאפיע|m:מיטאלאגיע|P:דיכטונגען|P:דיכטונג|T:ראמאנען|T:לעגענדעס|H:היסטאריע|S:וויסנשאפט|M:מיטאלאגיע|B:ביכער|A:קונסט|A:קולטור
yo|c:Ẹ̀ka|p:Ewì|P:Ewì|H:Ìtàn|S:Sáyẹ́nsì|F:Ìmòye|B:Àwọn ìwé|A:Àwọn ọnà|A:Àṣà
za|c:分类|p:Sei|l:Gyaez|f:Cwzyoz|m:Gojgaeqfangz|P:Sei|H:Lizsij|S:Gohyoz|F:Cietyoz|B:Saw|A:Yisuz|A:Vwnzva
zea|c:Categorie|f:Filosofie|m:Mytholohie|H:Geschiedenisse|S:Weêtenschap|F:Filosofie|B:Boek|A:Kunst|A:Cultuur
zgh|c:ⴰⵙⵎⵉⵍ|n:ⵓⵏⴳⴰⵍ|f:ⵜⴰⴼⵍⵙⵓⴼⵜ|T:ⵜⵓⵍⵍⵉⵙⵉⵏ|T:ⵓⵏⴳⴰⵍ|H:ⴰⵎⵣⵔⵓⵢ|S:ⵜⴰⵎⴰⵙⵙⴰⵏⵜ|F:ⵜⴰⴼⵍⵙⴰⴼⵜ|A:ⵜⴰⵥⵓⵕⵉ
zh|c:Category|p:诗歌|l:愛|n:長篇小說|s:短篇小说|f:哲学|m:神话学|P:诗歌作品|P:詩歌|L:爱情题材诗歌作品|T:短篇小说|T:童話|T:长篇小说|T:寓言|T:傳說|H:历史|S:科学|F:哲学|M:神話學|B:書籍|A:艺术|A:美术|A:文化
zh-classical|c:分類|l:愛|f:通幾|m:神話學|P:詩|T:童話|T:寓言|H:史部|S:經部|F:哲學|B:書籍|A:藝術|A:人文
zh-min-nan|c:Lūi-pia̍t|p:Koa-si|l:Ài|n:Tn̂g-phiⁿ siáu-soat|f:Tiat-ha̍k|m:Sîn-ōe-ha̍k|P:Koa-si|T:Gín-á-kó͘|T:Gū-giân|T:Thoân-soat|H:Le̍k-sú|S:Kho-ha̍k|F:Tiat-ha̍k|B:Chheh|A:Gē-su̍t|A:Bûn-hòa
zh-yue|c:Category|p:詩歌|l:愛|n:長篇小說|s:短篇小說|f:哲學|m:神話學|P:詩|T:短篇小說|T:童話|T:長篇小說|T:寓言|T:傳說|H:史|S:科學|F:哲學|M:神話學|B:書|A:藝術|A:文藝|A:文化
zu|c:Category|p:Inkondlo|l:Uthando|n:Itshelo|f:Injulalwazi|T:Izinganekwane|H:Umlando|S:ISayensi|F:Inkolelo|A:Ubuciko|A:Isiko
"""

    private const val WIKISOURCE = """
ar|P:قصائد|P:شعر|T:روايات|H:تاريخ|S:علوم|F:فلسفة|B:كتب
as|P:কবিতা|T:উপন্যাস
az|P:Şeirlər|P:Poeziya|T:Hekayələr|T:Nağıllar|T:Romanlar|T:Təmsillər|T:Əfsanələr|H:Tarix|S:Elm|F:Fəlsəfə|M:Mifologiya|B:Kitablar|A:İncəsənət|A:Mədəniyyət
ban
bcl
be|P:Вершы|P:Паэзія|L:Любоўная паэзія|T:Апавяданні|T:Казкі|T:Раманы|T:Байкі|H:Гісторыя|S:Навука|F:Філасофія|M:Міфалогія|B:Кнігі|A:Мастацтва|A:Культура
bg|P:Поезия
bn|P:কবিতা|T:ছোট গল্প|T:উপন্যাস|T:উপকথা
br|P:Barzhonegoù|T:Kontadennoù|B:Levrioù
bs|P:Poezija
ca|P:Poesia|L:Poesia amorosa|T:Contes|T:Novel·les|T:Faules|T:Llegendes|H:Història|S:Ciències|F:Filosofia|M:Mitologia|A:Cultura
cs|P:Poezie|T:Povídky|T:Pohádky|T:Romány|T:Bajky|T:Pověsti
cy|B:Llyfrau
da|P:Poesi|T:Noveller|T:Eventyr|T:Romaner|H:Historie|F:Filosofi
de|P:Gedicht|P:Versdichtung|T:Märchen|T:Roman|T:Fabel|T:Legende|H:Geschichte|F:Philosophie|B:Bücher
el|P:Ποίηση|T:Διηγήματα|T:Μυθιστορήματα|H:Ιστορία|S:Επιστήμες|F:Φιλοσοφία|M:Μυθολογία|B:Βιβλία Βικιθήκης
en|P:Poems|P:Poetry|L:Love poetry|T:Short stories|T:Fairy tales|T:Novels|T:Fables|T:Legends|H:History|S:Science|F:Philosophy|M:Mythology|B:Books|A:Art|A:Culture
eo|P:Poemoj|P:Poezio|T:Rakontoj|T:Fabeloj|T:Romanoj|T:Fabloj|H:Historio|S:Scienco|F:Filozofio|B:Libroj|A:Kulturo
es|P:Poesías|P:Poesía|T:Cuentos|T:Cuentos de hadas (Coll i Vehí tr.)|T:Fábulas|T:Leyendas|H:Historia|F:Filosofía|M:Mitología|A:Arte
et|P:Luule|T:Muinasjutud|T:Romaanid|H:Ajalugu|F:Filosoofia
eu|P:Olerkigintza|H:Historia|F:Filosofia|A:Artea|A:Kultura
fa|P:شعرها|T:داستان‌های کوتاه|H:تاریخ|S:علم|A:فرهنگ
fi|P:Runot|P:Runous|T:Sadut|T:Romaanit|H:Historia
fo|P:Yrking
fr|P:Poèmes|P:Poésie|L:Poèmes d'amour|T:Romans|T:Fables|H:Histoire|S:Sciences|F:Philosophie|M:Mythologie|B:Livres|A:Arts
gl|P:Poesía|T:Contos
gu
he|P:שירים|T:סיפורים|T:משל ונמשל|H:הסטוריה|F:פילוסופיה|B:ספרים
hi|P:कविता|T:उपन्यास|H:इतिहास|S:विज्ञान|F:दर्शनशास्त्र|A:कला|A:संस्कृति
hr|P:Poezija|T:Pripovijetke|T:Romani|H:Povijest
hu|P:Versek|T:Regények|H:Történelem|F:Filozófia|A:Művészet
hy|B:Գրքեր
id|P:Puisi|T:Cerita pendek|T:Novel|B:Buku
is
it|P:Poesie|T:Racconti|T:Fiabe|T:Romanzi|T:Favole|H:Storia|F:Filosofia|M:Mitologia|A:Arti|A:Cultura
ja|P:詩|H:歴史|S:科学|F:哲学|A:芸術|A:美術|A:文化
jv|P:Geguritan|T:Crita cekak|B:Buku
ka
kn
ko|P:시|T:단편소설|T:동화|T:장편소설|H:역사|S:과학|F:철학|B:책|A:예술|A:문화
la|P:Carmina|T:Mythistoriae|H:Historia|S:Scientia|F:Philosophia|M:Mythologia
li
lij
lt
mad
min
mk|A:Уметност
ml|P:കവിത|T:നോവലുകൾ|H:ചരിത്രം
mr
ms|S:Sains
my|S:သိပ္ပံ
nap|P:Puesia
nl|P:Poëzie|H:Geschiedenis|S:Wetenschap|A:Kunst|A:Cultuur
no|P:Dikt|P:Poesi|T:Noveller|T:Eventyr|T:Romaner|T:Sagn|H:Historie|F:Filosofi|A:Kultur
or
pa|P:ਕਵਿਤਾ|T:ਕਹਾਣੀਆਂ
pl|P:Utwory poetyckie|T:Opowiadania|T:Baśnie|T:Powieści|T:Bajki|T:Legendy|H:Historia|S:Nauka|F:Filozofia|M:Mitologia|B:Książki|A:Sztuka|A:Kultura
pms|P:Poesìa
pt|P:Poesia|T:Contos|T:Romances|T:Fábulas|H:História|S:Ciência|M:Mitologia|B:!Livros|A:Cultura
ro|P:Poezii|T:Basme|T:Romane|T:Fabule|T:Legende|H:Istorie|S:Știință|F:Filozofie|A:Cultură
ru|P:Стихотворения|P:Поэзия|T:Рассказы|T:Сказки|T:Романы|T:Басни|T:Легенды|H:История|S:Наука|F:Философия|M:Мифология|B:Книги|A:Искусство|A:Культура
sa
sah
sk|P:Poézia
sl|T:Romani|T:Basni|B:Knjige
sr|P:Поезија|L:Љубавна поезија|T:Приповетке|T:Бајке|T:Басне|H:Историја|S:Наука|F:Филозофија|A:Култура
su
sv|P:Poesi|T:Romaner|H:Historia|S:Naturvetenskap|F:Filosofi|A:Konst
ta|T:சிறுகதைகள்|T:புதினங்கள்|H:வரலாறு
tcy
te|P:పద్యములు|P:కవిత్వము
th|P:ร้อยกรอง
tl
tr|P:Şiirler|L:Aşktan bahseden şiirler|T:Hikâyeler|H:Tarih|F:Felsefe|B:Kitaplar|A:Sanat|A:Kültür
uk|P:Поезія|T:Оповідання|T:Казки|T:Байки|T:Легенди|H:Історія|S:Наука|A:Мистецтво
ur
vec|P:Poesie
vi|T:Truyện cổ tích|T:Tiểu thuyết|H:Lịch sử|B:Sách|A:Nghệ thuật|A:Văn hóa
wa
yi
zh|P:詩|H:历史|S:科学|F:哲學|B:書籍|A:藝術|A:美术|A:文化
zh-min-nan
"""

    private const val WIKIBOOKS = """
af
ar|H:تاريخ|S:علوم|F:فلسفة|B:كتب|A:ثقافة
az|P:Şeirlər|T:Nağıllar|H:Tarix|S:Elm|F:Fəlsəfə|B:Kitablar|A:İncəsənət|A:Mədəniyyət
ba
be|B:Кнігі
bg|T:Приказки
bn|H:ইতিহাস|S:বিজ্ঞান
bs
ca|H:Història|S:Ciència|B:Llibres
cs|H:Historie|F:Filozofie
cv
cy
da|H:Historie|B:Bøger
de|B:Buch
el|S:Επιστήμη|B:Βιβλία
en|S:Subject:Science|H:Subject:History|F:Subject:Philosophy|M:Book:Mythology
eo|S:Udk:5|B:Libroj
es|H:Historia|S:Ciencias|B:Libros|A:Arte|A:Cultura
et
eu
fa|H:تاریخ
fi|F:Filosofia|B:Kirjat
fr|H:Histoire|S:Classe 5 - Mathématique. Sciences exactes et naturelles|F:Philosophie|B:Livres
fy
gl|S:Ciencia|A:Arte e Cultura
he|H:היסטוריה|B:ספרים|A:אמנות
hi
hr
hu|P:Versek|A:Művészet
hy|S:Գիտություն
ia
id|P:Puisi|T:Dongeng|H:Sejarah|S:Ilmu|M:Mitologi|B:Buku|A:Seni
is|A:Menning
it|H:Storia|S:Scienze|F:Filosofia|B:Libri|A:Arte
ja|H:歴史|S:科学|A:芸術|A:文化
ka|H:ისტორია
kk
km
ko|H:역사|F:철학|M:신화
ku
la|B:Libri
li
lt|H:Istorija|B:Knygos
mg
min
mk
ml|S:ശാസ്ത്രം
mr
ms
ne
nl|H:Geschiedenis|S:Exacte wetenschap|F:Filosofie|B:Boek|A:Kunst
no|B:Bøker
oc
pa
pl|H:Historia
pt|H:História|F:Filosofia|A:Artes|A:Cultura
ro|H:Istorie
ru|H:История|S:Наука|B:Книги|A:Культура
sa
shn
si
sk
sl|B:Knjige
sq|B:Libra
sr
sv|H:Historia|F:Filosofi|A:Kultur
ta|S:அறிவியல்
te
tg
th|S:วิทยาศาสตร์|F:ปรัชญา|A:ศิลปะ
tl
tr|H:Tarih|F:Felsefe|B:Kitaplar|A:Sanat
tt|B:Китаплар
uk|S:Наука
ur
vi|H:Lịch sử|S:Khoa học|B:Sách|A:Mỹ thuật|A:Văn hóa
zh|H:歷史|S:科学|A:艺术
"""

    private const val WIKTIONARY = """
af
am
an
ang
ar|P:شعر|H:تاريخ|S:علوم|F:فلسفة|B:كتب|A:فن|A:ثقافة
ast|S:Ciencia
ay
az|H:Tarix|S:Elm
bcl
be|S:Навука
bew
bg|S:Наука
bjn
blk
bn|S:বিজ্ঞান
br
btm
ca|H:Història|S:Ciències|F:Filosofia|M:Mitologia|A:Art
chr
ckb
co
cs
csb
cy|A:Diwylliant
da|S:Videnskaber|A:Kunst
de
diq
dv
el|T:Παραμύθια|H:Ιστορία|S:Επιστήμες|F:Φιλοσοφία|M:Μυθολογία|A:Τέχνες
en|P:Poetry|T:Fairy tales|H:History|S:Sciences|F:Philosophy|M:Mythology|B:Books|A:Art|A:Culture
eo|H:Historio|S:Scienco|F:Filozofio|M:Mitologio|B:Libro|A:Arto|A:Kulturo
es|H:Historia|S:Ciencia|F:Filosofía|M:Mitología|A:Arte|A:Cultura
et
eu
fa|S:دانش‌ها|A:هنر
fi|H:Historia|F:Filosofia
fj
fo|S:Frøði
fr|P:Poésie|H:Histoire|S:Sciences|F:Philosophie|M:Mythologie|B:Livre|A:Art|A:Culture
fy
ga|S:Eolaíocht
gd|S:Eòlasan
gl|H:Historia|F:Filosofía|M:Mitoloxía|A:Arte
gn
gom
gor
gu
guw
gv
ha
he|H:היסטוריה|S:מדע וטכנולוגיה|F:פילוסופיה|M:מיתולוגיה
hi|H:इतिहास
hif
hr|H:Povijest|S:Znanosti|F:Filozofija|M:Mitologija|A:Umjetnost|A:Kultura
hsb
hu|H:Történelem|S:Tudományok|F:Filozófia|M:Mitológia|A:Kultura
hy
ia
id|S:Ilmu
ie
ig
io|H:Historio|S:Cienci|F:Filozofio|M:Mitologio
is
it|P:Poesia|H:Storia|S:Tecnologia e scienze applicate|F:Filosofia|M:Mitologia|A:Arte
iu
ja|P:詩|H:歴史|S:科学|F:哲学|M:神話|B:書物|A:芸術|A:文化
jbo
jv
ka
kaa
kbd
kcg
kk|S:Ғылымдар
kl
km
kn
ko|H:역사|S:과학|F:철학|M:신화|A:문화
ks
ku|P:Hunera şiîrê|H:Dîrok|S:Zanist|F:Felsefe|M:Mîtolojî|B:Kitêb|A:Huner|A:Kultur
kw
ky
la|S:Scientia|F:Philosophia|M:Mythologia|A:Artes
lb|S:Wëssenschaften|A:Konscht
li
lmo
ln
lo
lt
lv|H:Vēsture|S:Zinātne
mad
mg
mi
min
mk
ml|S:ശാസ്ത്രം
mn
mni
mnw|S:ဝေါဟာကွတ်ပညာဂမၠိုၚ်
mr
ms|H:Sejarah|S:Sains|F:Falsafah|M:Mitologi|B:Buku|A:Seni|A:Budaya
mt
my
na
nah|S:Tlamatiliztli
nds|S:Wetenschop|A:Kultuur
ne
nia
nl|P:Dichtkunst|H:Geschiedenis|S:Wetenschap|F:Filosofie|M:Mythologie|A:Kunst|A:Cultuur
nn
no|H:Historie|S:Vitenskap|F:Filosofi|M:Mytologi|A:Kunst|A:Kultur
oc|S:Sciéncias|M:Mitologia
om
or
pa
pl|A:Sztuka
pnb|P:شاعری|S:سائنس
ps
pt|H:História|S:Ciência|F:Filosofia|M:Mitologia|A:Arte|A:Cultura
qu
ro|P:Poezie|H:Istorie|S:Științe|F:Filozofie|M:Mitologie|A:Arte|A:Cultură
roa-rup
ru|P:Поэзия|T:Сказки|H:История|S:Наука|F:Философия|M:Мифология|B:Книги|A:Искусство|A:Культура
rw
sa
sat
scn
sd|S:سائنس
sg
sh|S:Nauke|A:Kultura
shn
shy
si|S:විද්‍යා|B:Books|A:කලාව|A:සංස්කෘතිය
simple
sk
skr
sl|S:Znanosti|A:Kultura
sm
so
sq|M:Mitologji
sr|S:Науке|F:Филозофија|B:Књиге|A:Арт|A:Култура
ss
st
su
sv|P:Poesi|H:Historia|S:Vetenskap|F:Filosofi|M:Mytologi|A:Konst|A:Samhälle och kultur
sw
ta|S:அறிவியல் பிரிவுகள்
tcy
te|A:కళలు
tg|S:Илмҳо
th|H:ประวัติศาสตร์|S:วิทยาศาสตร์|F:ปรัชญา|B:หนังสือ|A:วัฒนธรรม
ti
tk
tl
tn
tpi
tr|S:Bilim|F:Felsefe|M:Mitoloji|B:Kitap|A:Sanat|A:Kültür
ts
tt
ug
uk|H:Історія|S:Наука|F:Філософія|A:Мистецтво|A:Культура
ur|P:شاعری
uz
vec
vi|H:Lịch sử|S:Khoa học|F:Triết học|M:Thần thoại|B:Sách|A:Nghệ thuật|A:Văn hóa
vo|S:Nolavs|A:Lekan
wa|H:Mots d' istwere di tchaeke lingaedje|S:Mots des syinces di tchaeke lingaedje
wo
yi
yue
zgh
zh|P:詩|H:歷史|S:科學|F:哲學|M:神話|B:書|A:藝術|A:文化
zh-min-nan
zu
"""
}
