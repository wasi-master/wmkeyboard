package com.wasimaster.wmkeyboard.core.tools.calendar

import com.wasimaster.wmkeyboard.core.endpoints.ServiceEndpoint
import com.wasimaster.wmkeyboard.core.endpoints.ServiceEndpoints
import com.wasimaster.wmkeyboard.core.tools.ToolHttp

/**
 * Where the "On this day" feed (#1589) takes a day's events from in each
 * Wikipedia. The feed's answer does not say, and the CC BY-SA text has to
 * be credited with a link to its page, so the page names are kept here. They
 * are the ones the feed itself reads (`lib/day-languages.js` in Wikimedia's
 * wikifeeds), and its languages are the only ones it answers for.
 */
internal object OnThisDayPages {

    /**
     * One Wikipedia: its twelve months as its page names spell them, the
     * name of a day's article, and of the list its editors pick for that day.
     */
    private class Wiki(
        months: String,
        private val article: (month: String, day: Int) -> String,
        private val picked: (month: String, day: Int, number: Int) -> String,
    ) {
        private val months = months.split(',')

        fun page(month: Int, day: Int, selected: Boolean): String {
            val name = months[month - 1]
            return if (selected) picked(name, day, month) else article(name, day)
        }
    }

    private val wikis: Map<String, Wiki> = mapOf(
        "ar" to Wiki(
            "يناير,فبراير,مارس,أبريل,مايو,يونيو,يوليو,أغسطس,سبتمبر,أكتوبر,نوفمبر,ديسمبر",
            { m, d -> "${d}_$m" },
            { m, d, _ -> "ويكيبيديا:في_هذا_اليوم/${d}_$m" },
        ),
        "bs" to Wiki(
            "januar,februar,mart,april,maj,juni,juli,august,septembar,oktobar,novembar,decembar",
            { m, d -> "$d._$m" },
            { m, d, _ -> "Šablon:Na_današnji_dan/$d._$m" },
        ),
        "cs" to Wiki(
            "leden,únor,březen,duben,květen,červen,červenec,srpen,září,říjen,listopad,prosinec",
            { m, d -> "$d._$m" },
            { m, d, _ -> "Wikipedie:Vybraná_výročí_dne/$d._$m" },
        ),
        "de" to Wiki(
            "Januar,Februar,März,April,Mai,Juni,Juli,August,September,Oktober,November,Dezember",
            { m, d -> "$d._$m" },
            { m, d, _ -> "Wikipedia:Hauptseite/Jahrestage/$m/$d" },
        ),
        "en" to Wiki(
            "January,February,March,April,May,June,July,August,September,October,November,December",
            { m, d -> "${m}_$d" },
            { m, d, _ -> "Wikipedia:Selected_anniversaries/${m}_$d" },
        ),
        "es" to Wiki(
            "enero,febrero,marzo,abril,mayo,junio,julio,agosto,septiembre,octubre,noviembre,diciembre",
            { m, d -> "${d}_de_$m" },
            { m, d, _ -> "Plantilla:Efemérides_-_${d}_de_$m" },
        ),
        "fr" to Wiki(
            "janvier,février,mars,avril,mai,juin,juillet,août,septembre,octobre,novembre,décembre",
            { m, d -> (if (d == 1) "1er" else "$d") + "_$m" },
            // The first of April, June, July and August are spelt with a plain 1 there.
            { m, d, n -> "Wikipédia:Éphéméride/" + (if (d == 1 && n !in setOf(4, 6, 7, 8)) "1er" else "$d") + "_$m" },
        ),
        "it" to Wiki(
            "gennaio,febbraio,marzo,aprile,maggio,giugno,luglio,agosto,settembre,ottobre,novembre,dicembre",
            { m, d -> "${d}_$m" },
            { m, d, _ -> "Template:PaginaPrincipale/Attualita/${d}_$m" },
        ),
        "pt" to Wiki(
            "janeiro,fevereiro,março,abril,maio,junho,julho,agosto,setembro,outubro,novembro,dezembro",
            { m, d -> "${d}_de_$m" },
            { m, d, _ -> "Wikipédia:Efemérides/${d}_de_$m" },
        ),
        "ru" to Wiki(
            "января,февраля,марта,апреля,мая,июня,июля,августа,сентября,октября,ноября,декабря",
            { m, d -> "${d}_$m" },
            { _, d, n -> "Шаблон:События_дня/" + n.toString().padStart(2, '0') + "-$d" },
        ),
        "sv" to Wiki(
            "januari,februari,mars,april,maj,juni,juli,augusti,september,oktober,november,december",
            { m, d -> "${d}_$m" },
            { m, d, _ -> "Mall:${d}_$m" },
        ),
        "tr" to Wiki(
            "Ocak,Şubat,Mart,Nisan,Mayıs,Haziran,Temmuz,Ağustos,Eylül,Ekim,Kasım,Aralık",
            { m, d -> "${d}_$m" },
            { m, d, _ -> "Şablon:Tarihte_bugün/${d}_$m" },
        ),
        "uk" to Wiki(
            "січня,лютого,березня,квітня,травня,червня,липня,серпня,вересня,жовтня,листопада,грудня",
            { m, d -> "${d}_$m" },
            { m, d, _ -> "Вікіпедія:Проект:Цей_день_в_історії/${d}_$m" },
        ),
        "zh" to Wiki(
            "1月,2月,3月,4月,5月,6月,7月,8月,9月,10月,11月,12月",
            { m, d -> "$m${d}日" },
            { m, d, _ -> "Wikipedia:历史上的今天/$m${d}日" },
        ),
    )

    val languages: List<String> = wikis.keys.toList()

    /**
     * The page's address on Wikipedia itself, to open in a browser. Not an
     * address the keyboard calls, so a feed moved to another server still
     * credits the page its text was written on.
     */
    fun url(language: String, month: Int, day: Int, selected: Boolean): String {
        val site = ServiceEndpoints.expandLang(ServiceEndpoint.WIKIPEDIA.default, language)
        val page = wikis[language]?.page(month, day, selected) ?: return site
        // Colons and slashes are left as they are, as in the wiki's own links.
        return "$site/wiki/" + ToolHttp.encode(page).replace("%3A", ":").replace("%2F", "/")
    }
}
