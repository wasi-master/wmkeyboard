package com.wasimaster.wmkeyboard.core.tools

import com.wasimaster.wmkeyboard.core.settings.ToolbarTool

/**
 * What people call the tools in the languages they type (#1979): the words
 * [SmartSuggest.defaultKeywordsFor] adds to the English ones for each enabled
 * language. Chinese, Japanese and Korean have theirs in
 * [SmartSuggest.defaultKeywords], by script.
 *
 * The rule for a word is the one the English list keeps: what someone types to
 * mean the tool, one word long, and not a word of everyday prose. So Dutch has
 * no "weer" for the weather (it is "again" more often) and Russian no "темы"
 * for the themes (it is "topics"). A tool with no such word is left out, and
 * the English one still opens it.
 */
internal object ToolWords {

    /** The words of the languages with these ids for [tool], in the ids' order. */
    fun of(tool: ToolbarTool, languages: Set<String>): List<String> =
        languages.flatMap { parsed(it)[tool].orEmpty() }

    private val cache = HashMap<String, Map<ToolbarTool, List<String>>>()

    @Synchronized
    private fun parsed(language: String): Map<ToolbarTool, List<String>> = cache.getOrPut(language) {
        SmartSuggest.decodeKeywords(words(language))
    }

    /** The languages there are words for. */
    val languages: Set<String>
        get() = setOf(
            "fa", "ar", "ur", "he", "bn", "hi", "mr", "gu", "ta", "te", "ru", "uk", "de",
            "fr", "es", "pt", "it", "ro", "tr", "pl", "cs", "hu", "nl", "sv", "id", "el",
        )

    /**
     * [language]'s words in the form [SmartSuggest.decodeKeywords] reads, blank
     * for a language with none. A `when` and not a map, so only the languages
     * asked for reach the heap: all of them together are about 15 KB.
     */
    private fun words(language: String): String = when (language) {
        "fa" -> "TRANSLATE=ترجمه,مترجم;CALCULATOR=ماشین\u200Cحساب;STICKER=استیکر;EMOJI=ایموجی;WEATHER=هواشناسی;" +
            "CLIPBOARD=کلیپ\u200Cبورد;PASSWORD_GEN=گذرواژه;SYMBOLS=نمادها;HANDWRITING=دست\u200Cنویس;" +
            "DICTIONARY=لغت\u200Cنامه,واژه\u200Cنامه;CALENDAR=تقویم;COMPASS=قطب\u200Cنما;CLOCK=آلارم,تایمر,کرنومتر;" +
            "GALLERY=گالری;CAMERA=دوربین;NOTES=یادداشت;THEMES=پوسته;BROWSER=مرورگر;WIKIPEDIA=ویکی\u200Cپدیا"
        "ar" -> "TRANSLATE=ترجمة,مترجم;CALCULATOR=حاسبة;CURRENCY=عملات;STICKER=ملصقات;EMOJI=إيموجي;WEATHER=طقس;" +
            "CLIPBOARD=الحافظة;DICTIONARY=قاموس;CALENDAR=تقويم;COMPASS=بوصلة;CLOCK=منبه;CAMERA=كاميرا;" +
            "NOTES=ملاحظات;THEMES=سمات;BROWSER=متصفح;WIKIPEDIA=ويكيبيديا"
        "ur" -> "TRANSLATE=ترجمہ;CALCULATOR=کیلکولیٹر;CURRENCY=کرنسی;STICKER=اسٹیکر;EMOJI=ایموجی;WEATHER=موسم;" +
            "PASSWORD_GEN=پاسورڈ;DICTIONARY=لغت;CALENDAR=کیلنڈر;COMPASS=قطب\u200Cنما;CLOCK=الارم,ٹائمر;" +
            "GALLERY=گیلری;CAMERA=کیمرہ;THEMES=تھیم;BROWSER=براؤزر;WIKIPEDIA=ویکیپیڈیا"
        "he" -> "TRANSLATE=תרגום;CALCULATOR=מחשבון;STICKER=מדבקה,מדבקות;DICTIONARY=מילון;COMPASS=מצפן;CLOCK=טיימר;" +
            "GALLERY=גלריה;CAMERA=מצלמה;NOTES=פתקים;BROWSER=דפדפן;PASSWORD_GEN=סיסמה;WIKIPEDIA=ויקיפדיה"
        "bn" -> "TRANSLATE=অনুবাদ;CALCULATOR=ক্যালকুলেটর;STICKER=স্টিকার;EMOJI=ইমোজি;WEATHER=আবহাওয়া;" +
            "CLIPBOARD=ক্লিপবোর্ড;PASSWORD_GEN=পাসওয়ার্ড;HANDWRITING=হাতেরলেখা;DICTIONARY=অভিধান;GRAMMAR=ব্যাকরণ;" +
            "CALENDAR=ক্যালেন্ডার;COMPASS=কম্পাস;CLOCK=অ্যালার্ম,টাইমার;GALLERY=গ্যালারি;CAMERA=ক্যামেরা;NOTES=নোট;" +
            "THEMES=থিম;BROWSER=ব্রাউজার;WIKIPEDIA=উইকিপিডিয়া"
        "hi" -> "TRANSLATE=अनुवाद;CALCULATOR=कैलकुलेटर;STICKER=स्टिकर;EMOJI=इमोजी;WEATHER=मौसम;CLIPBOARD=क्लिपबोर्ड;" +
            "PASSWORD_GEN=पासवर्ड;DICTIONARY=शब्दकोश;GRAMMAR=व्याकरण;CALENDAR=कैलेंडर;COMPASS=कंपास;" +
            "CLOCK=अलार्म,टाइमर;GALLERY=गैलरी;CAMERA=कैमरा;NOTES=नोट्स;THEMES=थीम;BROWSER=ब्राउज़र;WIKIPEDIA=विकिपीडिया"
        "mr" -> "TRANSLATE=भाषांतर;CALCULATOR=कॅल्क्युलेटर;STICKER=स्टिकर;EMOJI=इमोजी;WEATHER=हवामान;" +
            "DICTIONARY=शब्दकोश;GRAMMAR=व्याकरण;CALENDAR=दिनदर्शिका;CAMERA=कॅमेरा;NOTES=नोंदी"
        "gu" -> "TRANSLATE=અનુવાદ;CALCULATOR=કેલ્ક્યુલેટર;STICKER=સ્ટિકર;EMOJI=ઇમોજી;WEATHER=હવામાન;" +
            "DICTIONARY=શબ્દકોશ;GRAMMAR=વ્યાકરણ;CALENDAR=કેલેન્ડર;CAMERA=કેમેરા;NOTES=નોંધ"
        "ta" -> "TRANSLATE=மொழிபெயர்ப்பு;CALCULATOR=கால்குலேட்டர்;STICKER=ஸ்டிக்கர்;WEATHER=வானிலை;" +
            "DICTIONARY=அகராதி;GRAMMAR=இலக்கணம்;CALENDAR=நாட்காட்டி;CAMERA=கேமரா;NOTES=குறிப்புகள்"
        "te" -> "TRANSLATE=అనువాదం;CALCULATOR=కాలిక్యులేటర్;STICKER=స్టిక్కర్;WEATHER=వాతావరణం;" +
            "DICTIONARY=నిఘంటువు;GRAMMAR=వ్యాకరణం;CALENDAR=క్యాలెండర్;CAMERA=కెమెరా;NOTES=గమనికలు"
        "ru" -> "TRANSLATE=переводчик;CALCULATOR=калькулятор;UNIT_CONVERT=конвертер;CURRENCY=валюта;" +
            "STICKER=стикер,стикеры;EMOJI=эмодзи;WEATHER=погода;CLIPBOARD=буфер;PASSWORD_GEN=пароль;SYMBOLS=символы;" +
            "VOICE=диктовка;DICTIONARY=словарь;GRAMMAR=грамматика;CALENDAR=календарь;COMPASS=компас;" +
            "CLOCK=будильник,таймер,секундомер;GALLERY=галерея;CAMERA=камера;NOTES=заметки;BROWSER=браузер;" +
            "FILES=файлы;WIKIPEDIA=википедия,вики"
        "uk" -> "TRANSLATE=перекладач;CALCULATOR=калькулятор;UNIT_CONVERT=конвертер;CURRENCY=валюта;" +
            "STICKER=стікер,наліпка;EMOJI=емодзі;WEATHER=погода;CLIPBOARD=буфер;PASSWORD_GEN=пароль;SYMBOLS=символи;" +
            "VOICE=диктування;DICTIONARY=словник;GRAMMAR=граматика;CALENDAR=календар;COMPASS=компас;" +
            "CLOCK=будильник,таймер,секундомір;GALLERY=галерея;CAMERA=камера;NOTES=нотатки;BROWSER=браузер;" +
            "FILES=файли;WIKIPEDIA=вікіпедія,вікі"
        "de" -> "TRANSLATE=übersetzer;CALCULATOR=rechner,taschenrechner;UNIT_CONVERT=umrechner;CURRENCY=währung;" +
            "WEATHER=wetter;CLIPBOARD=zwischenablage;SNIPPETS=textbausteine;PASSWORD_GEN=passwort;SYMBOLS=symbole;" +
            "VOICE=diktieren;HANDWRITING=handschrift;DICTIONARY=wörterbuch;GRAMMAR=grammatik;CALENDAR=kalender;" +
            "COMPASS=kompass;CLOCK=wecker,stoppuhr;GALLERY=galerie;CAMERA=kamera;NOTES=notizen;FILES=dateien"
        "fr" -> "TRANSLATE=traduire,traduction;CALCULATOR=calculatrice;UNIT_CONVERT=convertisseur;CURRENCY=devises;" +
            "STICKER=autocollant;WEATHER=météo;CLIPBOARD=pressepapiers;PASSWORD_GEN=motdepasse;SYMBOLS=symboles;" +
            "VOICE=dicter;DICTIONARY=dictionnaire;GRAMMAR=grammaire;CALENDAR=calendrier;COMPASS=boussole;" +
            "CLOCK=alarme,minuteur,chronomètre;GALLERY=galerie;CAMERA=caméra;BROWSER=navigateur;FILES=fichiers;" +
            "WIKIPEDIA=wikipédia"
        "es" -> "TRANSLATE=traducir,traductor;CALCULATOR=calculadora;UNIT_CONVERT=conversor;CURRENCY=divisas;" +
            "STICKER=pegatina;WEATHER=clima;CLIPBOARD=portapapeles;PASSWORD_GEN=contraseña;SYMBOLS=símbolos;" +
            "VOICE=dictar;DICTIONARY=diccionario;GRAMMAR=gramática;CALENDAR=calendario;COMPASS=brújula;" +
            "CLOCK=alarma,temporizador,cronómetro;GALLERY=galería;CAMERA=cámara;NOTES=notas;BROWSER=navegador;FILES=archivos"
        "pt" -> "TRANSLATE=traduzir,tradutor;CALCULATOR=calculadora;UNIT_CONVERT=conversor;CURRENCY=câmbio;" +
            "STICKER=figurinha;WEATHER=clima;PASSWORD_GEN=senha;SYMBOLS=símbolos;VOICE=ditar;DICTIONARY=dicionário;" +
            "GRAMMAR=gramática;CALENDAR=calendário;COMPASS=bússola;CLOCK=alarme,temporizador,cronômetro;" +
            "GALLERY=galeria;CAMERA=câmera;NOTES=notas;BROWSER=navegador;FILES=arquivos"
        "it" -> "TRANSLATE=tradurre,traduttore;CALCULATOR=calcolatrice;UNIT_CONVERT=convertitore;CURRENCY=valuta;" +
            "STICKER=adesivo;WEATHER=meteo;CLIPBOARD=appunti;SYMBOLS=simboli;VOICE=dettatura;DICTIONARY=dizionario;" +
            "GRAMMAR=grammatica;CALENDAR=calendario;COMPASS=bussola;CLOCK=sveglia,cronometro;GALLERY=galleria;" +
            "CAMERA=fotocamera"
        "ro" -> "TRANSLATE=traducere;WEATHER=meteo;PASSWORD_GEN=parolă;DICTIONARY=dicționar;GRAMMAR=gramatică;" +
            "COMPASS=busolă;CLOCK=alarmă,cronometru;GALLERY=galerie;NOTES=notițe;FILES=fișiere"
        "tr" -> "TRANSLATE=çeviri,çevir;CALCULATOR=hesapmakinesi;CURRENCY=döviz;STICKER=çıkartma;" +
            "WEATHER=havadurumu;CLIPBOARD=pano;PASSWORD_GEN=şifre;SYMBOLS=semboller;DICTIONARY=sözlük;" +
            "GRAMMAR=dilbilgisi;CALENDAR=takvim;COMPASS=pusula;CLOCK=kronometre;GALLERY=galeri;CAMERA=kamera;" +
            "NOTES=notlar;THEMES=temalar;BROWSER=tarayıcı;FILES=dosyalar;WIKIPEDIA=vikipedi"
        "pl" -> "TRANSLATE=tłumacz;CALCULATOR=kalkulator;UNIT_CONVERT=przelicznik;CURRENCY=waluty;STICKER=naklejka;" +
            "WEATHER=pogoda;CLIPBOARD=schowek;PASSWORD_GEN=hasło;SYMBOLS=symbole;VOICE=dyktowanie;" +
            "DICTIONARY=słownik;GRAMMAR=gramatyka;CALENDAR=kalendarz;COMPASS=kompas;CLOCK=budzik,minutnik,stoper;" +
            "GALLERY=galeria;CAMERA=aparat;NOTES=notatki;THEMES=motywy;BROWSER=przeglądarka;FILES=pliki"
        "cs" -> "TRANSLATE=překladač;CALCULATOR=kalkulačka;UNIT_CONVERT=převodník;CURRENCY=měny;STICKER=nálepka;" +
            "WEATHER=počasí;CLIPBOARD=schránka;PASSWORD_GEN=heslo;SYMBOLS=symboly;DICTIONARY=slovník;" +
            "GRAMMAR=gramatika;CALENDAR=kalendář;COMPASS=kompas;CLOCK=budík,časovač,stopky;GALLERY=galerie;" +
            "CAMERA=fotoaparát;NOTES=poznámky;THEMES=motivy;BROWSER=prohlížeč;FILES=soubory"
        "hu" -> "TRANSLATE=fordítás,fordító;CALCULATOR=számológép;UNIT_CONVERT=átváltás;CURRENCY=valuta;" +
            "STICKER=matrica;WEATHER=időjárás;CLIPBOARD=vágólap;PASSWORD_GEN=jelszó;DICTIONARY=szótár;" +
            "GRAMMAR=nyelvtan;CALENDAR=naptár;COMPASS=iránytű;CLOCK=ébresztő,időzítő,stopper;GALLERY=galéria;" +
            "CAMERA=kamera;NOTES=jegyzetek;BROWSER=böngésző;FILES=fájlok"
        "nl" -> "TRANSLATE=vertalen,vertaler;CALCULATOR=rekenmachine;UNIT_CONVERT=omrekenen;CURRENCY=valuta;" +
            "WEATHER=weerbericht;CLIPBOARD=klembord;PASSWORD_GEN=wachtwoord;SYMBOLS=symbolen;VOICE=dicteren;" +
            "HANDWRITING=handschrift;DICTIONARY=woordenboek;GRAMMAR=grammatica;CALENDAR=agenda,kalender;" +
            "COMPASS=kompas;CLOCK=wekker;GALLERY=galerij;NOTES=notities;FILES=bestanden"
        "sv" -> "TRANSLATE=översätt;CALCULATOR=kalkylator,miniräknare;CURRENCY=valuta;STICKER=klistermärke;" +
            "WEATHER=väder;CLIPBOARD=urklipp;PASSWORD_GEN=lösenord;SYMBOLS=symboler;DICTIONARY=ordbok;" +
            "GRAMMAR=grammatik;CALENDAR=kalender;COMPASS=kompass;CLOCK=väckarklocka,stoppur;GALLERY=galleri;" +
            "CAMERA=kamera;NOTES=anteckningar;FILES=filer"
        "id" -> "TRANSLATE=terjemah,terjemahkan;CALCULATOR=kalkulator;UNIT_CONVERT=konversi;STICKER=stiker;" +
            "WEATHER=cuaca;SYMBOLS=simbol;DICTIONARY=kamus;CALENDAR=kalender;COMPASS=kompas;GALLERY=galeri;" +
            "CAMERA=kamera;NOTES=catatan;BROWSER=peramban;FILES=berkas"
        "el" -> "TRANSLATE=μετάφραση;CALCULATOR=αριθμομηχανή;UNIT_CONVERT=μετατροπή;STICKER=αυτοκόλλητο;" +
            "WEATHER=καιρός;CLIPBOARD=πρόχειρο;PASSWORD_GEN=κωδικός;DICTIONARY=λεξικό;GRAMMAR=γραμματική;" +
            "CALENDAR=ημερολόγιο;COMPASS=πυξίδα;CLOCK=ξυπνητήρι,χρονόμετρο;CAMERA=κάμερα;NOTES=σημειώσεις;FILES=αρχεία"
        else -> ""
    }
}
