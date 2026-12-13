package com.wasimaster.wmkeyboard.ime.browser

import org.json.JSONArray
import org.json.JSONObject
import org.json.JSONTokener

/** A drop-down list or a date box that was tapped in the page, read for the panel to draw its own. */
internal data class PagePicker(
    /** Where it is: which of the page's documents, and which of that one's boxes. */
    val document: Int,
    val element: Int,
    /** `select`, or the input's type: `date`, `time`, `color` and so on. */
    val type: String,
    val label: String,
    val value: String,
    val multiple: Boolean,
    val choices: List<PageChoice>,
)

/**
 * The few lines of script the browser runs in a page, each a question with
 * one answer. They are only ever run by the keyboard and answer it alone;
 * nothing here is left behind in the page, and the page is given no way to
 * call the keyboard.
 *
 * Pages inside a page are reached where the two come from the same site. A
 * frame of another site is closed to scripts, so what is in one of those can
 * be typed into but not read out or picked from here.
 */
internal object BrowserPageScripts {

    /** Every document that can be reached, the page's own first. */
    private const val DOCUMENTS =
        "var ds=[];(function f(d){ds.push(d);var n=d.querySelectorAll('iframe,frame');" +
            "for(var i=0;i<n.length;i++){try{if(n[i].contentDocument)f(n[i].contentDocument);}catch(e){}}})(document);"

    /** The focused element, through the frames, in `a`. */
    private const val ACTIVE =
        "var a=document.activeElement;while(a){var c=null;try{c=a.contentDocument;}catch(e){}if(!c)break;a=c.activeElement;}"

    private const val PICKERS = "select,input"

    /** The selected text: in a box of the page's, or on the page. Never out of a password box. */
    val selectedText: String =
        "(function(){try{" + ACTIVE +
            "if(a&&a.type!=='password'&&typeof a.value==='string'){var s=null,e=null;try{s=a.selectionStart;e=a.selectionEnd;}catch(x){}" +
            "if(typeof s==='number'&&e>s)return a.value.substring(s,e);}" +
            DOCUMENTS +
            "for(var i=0;i<ds.length;i++){var t=String(ds[i].getSelection?ds[i].getSelection():'');if(t)return t;}" +
            "}catch(x){}return '';})()"

    /** Brings the box being typed into above the keys that came up. */
    const val SHOW_FIELD: String =
        "(function(){try{" + ACTIVE +
            "if(a&&a!==document.body&&a.scrollIntoView)a.scrollIntoView({block:'center',inline:'nearest'});}catch(x){}})()"

    /** Takes the caret out of the page's box. */
    const val LEAVE_FIELD: String = "(function(){try{" + ACTIVE + "if(a&&a.blur)a.blur();}catch(x){}})()"

    /** Nothing plays on in a browser that is not on screen. */
    const val STOP_MEDIA: String =
        "(function(){try{" + DOCUMENTS +
            "ds.forEach(function(d){d.querySelectorAll('video,audio').forEach(function(m){m.pause();});});}catch(x){}})()"

    /**
     * The drop-down list or date box that has just been focused, as JSON, or
     * an empty string. It is let go of in the same breath, which closes
     * whatever the WebView tried to open for it: those are dialogs of an
     * app's window, and a keyboard has none.
     */
    const val PICKER: String =
        "(function(){try{" + ACTIVE +
            "if(!a||a.disabled)return '';var s=a.tagName==='SELECT',t=s?'select':a.type;" +
            "if(!s&&(a.tagName!=='INPUT'||a.readOnly||['date','time','datetime-local','month','week','color'].indexOf(t)<0))return '';" +
            DOCUMENTS +
            "var d=ds.indexOf(a.ownerDocument);if(d<0)return '';" +
            "var i=Array.prototype.indexOf.call(a.ownerDocument.querySelectorAll('" + PICKERS + "'),a);" +
            "var l='';try{l=(a.labels&&a.labels[0]&&a.labels[0].innerText)||a.getAttribute('aria-label')||'';}catch(x){}" +
            "var o=[];if(s)for(var k=0;k<a.options.length&&k<500;k++){var p=a.options[k];if(p.hidden)continue;" +
            "o.push({i:k,t:p.label||p.text,s:p.selected,d:p.disabled||(p.parentNode&&p.parentNode.disabled===true)});}" +
            "a.blur();return JSON.stringify({d:d,i:i,t:t,l:l.substring(0,120),v:a.value,m:!!a.multiple,o:o});" +
            "}catch(x){return '';}})()"

    /** Picks option [index]; in a list of several, turns it over. */
    fun choose(picker: PagePicker, index: Int): String = onPicker(
        picker,
        "var o=e.options[$index];if(!o)return false;" +
            if (picker.multiple) "o.selected=!o.selected;" else "e.selectedIndex=$index;",
    )

    /** Writes a date box's value, past the setter a page's framework may have put over it. */
    fun write(picker: PagePicker, value: String): String = onPicker(
        picker,
        "var v=${JSONObject.quote(value)};var w=e.ownerDocument.defaultView;" +
            "Object.getOwnPropertyDescriptor(w.HTMLInputElement.prototype,'value').set.call(e,v);if(v!==''&&e.value==='')return false;",
    )

    private fun onPicker(picker: PagePicker, act: String): String =
        "(function(){try{" + DOCUMENTS +
            "var e=ds[${picker.document}].querySelectorAll('$PICKERS')[${picker.element}];if(!e)return false;" + act +
            "var E=e.ownerDocument.defaultView.Event;" +
            "e.dispatchEvent(new E('input',{bubbles:true}));e.dispatchEvent(new E('change',{bubbles:true}));return true;" +
            "}catch(x){return false;}})()"

    /** The string a script answered with; `evaluateJavascript` hands it over as JSON. */
    fun stringOf(answer: String?): String =
        runCatching { JSONTokener(answer.orEmpty()).nextValue() as? String }.getOrNull().orEmpty()

    fun pickerOf(answer: String?): PagePicker? {
        val json = stringOf(answer).ifEmpty { return null }
        return runCatching {
            val read = JSONObject(json)
            val options = read.optJSONArray("o") ?: JSONArray()
            PagePicker(
                document = read.getInt("d"),
                element = read.getInt("i"),
                type = read.getString("t"),
                label = read.optString("l").trim(),
                value = read.optString("v"),
                multiple = read.optBoolean("m"),
                choices = List(options.length()) { at ->
                    val option = options.getJSONObject(at)
                    PageChoice(
                        index = option.getInt("i"),
                        label = option.optString("t").trim(),
                        selected = option.optBoolean("s"),
                        enabled = !option.optBoolean("d"),
                    )
                },
            )
        }.getOrNull()
    }
}
