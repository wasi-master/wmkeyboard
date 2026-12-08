package com.wasimaster.wmkeyboard.core.tools.zim

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZimArticleTest {

    private fun read(html: String, path: String = "Cat", title: String = "Cat", namespaced: Boolean = false, links: Int = 50) =
        ZimArticle.read(ZimFile.Page(path, title, html), namespaced, links)

    @Test
    fun `a wiki page becomes its text`() {
        val article = read(
            """<!DOCTYPE html><html><head><title>Cat</title>
              <link rel="canonical" href="https://en.wikipedia.org/wiki/Cat">
              <style>.a { color: red }</style><script>document.write("<p>no</p>")</script></head>
              <body><h1 class="section-heading"><span>Cat</span></h1>
              <div class="hatnote">For other uses, see <a href="Cat_(disambiguation)">Cat</a>.</div>
              <table class="infobox biota"><tr><td>Box<table><tr><td>inner</td></tr></table></td></tr></table>
              <p>The <b>cat</b> is a <a href="./Mammal#Types" title="Mammal">small
              mammal</a>.<sup class="mw-ref reference"><a href="#cite-1">[1]</a></sup></p>
              <p>It purrs &amp; sleeps&nbsp;&#8212; a&nbsp;lot.</p>
              <section><h2 id="Food">Food<span class="mw-editsection">[edit]</span></h2>
              <p>Cats eat:</p><ul><li>fish</li><li><p>meat</p></li><li><img src="x.png"></li></ul>
              <h3>Table</h3>
              <table><tr><th>Food</th><th>Share</th></tr><tr><td>Fish</td><td>40%</td></tr></table>
              </section>
              <h2>References</h2><div class="reflist"><ol class="references"><li>A book</li></ol></div>
              <!--htdig_noindex--><div>This article is issued from
              <a class="external" href="https://en.wikipedia.org/">Wikipedia</a>.</div><!--/htdig_noindex-->
              <script src="script.js"></script></body></html>""",
        )
        assertEquals("Cat", article.title)
        assertEquals("https://en.wikipedia.org/wiki/Cat", article.url)
        assertEquals("The cat is a small mammal.\n\nIt purrs & sleeps — a lot.", article.lead)
        assertEquals(
            listOf(
                "The cat is a small mammal.",
                "It purrs & sleeps — a lot.",
                "== Food ==",
                "Cats eat:",
                "• fish\n• meat",
                "=== Table ===",
                "Food | Share\nFish | 40%",
                "This article is issued from Wikipedia.",
            ),
            article.text.split("\n\n"),
        )
        assertEquals(listOf(ZimArticle.Link("Mammal", "Mammal")), article.links)
        assertEquals("https://en.wikipedia.org/wiki/Mammal", article.urlOf(article.links.single()))
        assertEquals("https://en.wikipedia.org/wiki/AC/DC_%28band%29", article.urlOf(ZimArticle.Link("", "AC/DC (band)")))
    }

    @Test
    fun `an article's pictures are noted where they stand`() {
        val article = read(
            """<table class="infobox"><tr><td><img src="../I/Cat.jpg.webp" width="220" alt="A cat"></td></tr></table>
              <p>The cat.</p>
              <h2>Pages</h2><p>Lead.</p>
              <figure><img src="./_assets_/Kitten.png"><figcaption>A <b>kitten</b> &lt;3</figcaption></figure>
              <p>More.</p>
              <div class="navbox"><img src="Flag.png" width="20"></div>
              <figure><img src="Drawing.svg"></figure>
              <h2>Empty</h2><figure><img src="End.jpg"></figure>""",
        )
        assertEquals(listOf("The cat.", "== Pages ==", "Lead.", "More."), article.text.split("\n\n"))
        assertEquals(
            listOf(
                ZimArticle.Picture("I/Cat.jpg.webp", "A cat", 0),
                ZimArticle.Picture("_assets_/Kitten.png", "A kitten <3", 3),
                // Its heading went for having no text under it, so it comes after the last paragraph.
                ZimArticle.Picture("End.jpg", "", 4),
            ),
            article.pictures,
        )
    }

    @Test
    fun `a picture's path keeps its namespace in an older file`() {
        assertEquals("I/m/Cat.jpg", ZimArticle.picturePath("Cat", "../I/m/Cat.jpg", namespaced = true))
        assertEquals(null, ZimArticle.picturePath("Cat", "../I/m/Cat.svg", namespaced = true))
        assertEquals(null, ZimArticle.picturePath("Cat", "https://example.org/Cat.jpg", namespaced = false))
    }

    @Test
    fun `a page that names no address of its own gives none to its links`() {
        val article = read("""<link rel="canonical" href="javascript:alert(1)"><a href="Dog">dog</a>""")
        assertEquals("", article.url)
        assertEquals("", article.urlOf(article.links.single()))
    }

    @Test
    fun `scripts are text to skip, whatever is in them`() {
        for (script in listOf("<script>if (a < b) { x('</p>') }</script>", "<SCRIPT\n>1</SCRIPT >", "<script>never closed")) {
            val article = read("<p>Before.</p>$script<p>After.</p>")
            assertFalse(article.text, "x(" in article.text || "never" in article.text || "1" in article.text)
            assertTrue(article.text.startsWith("Before."))
        }
        assertEquals("After.", read("<scripting>After.</scripting>").text)
    }

    @Test
    fun `hidden parts stay out`() {
        assertEquals("Seen.", read("""<div style="display: none">Not<div>this</div></div><p>Seen.</p>""").text)
        assertEquals("Seen.", read("""<span class="x Z3988"></span><p>Seen.</p><div role="navigation">Menu</div>""").text)
    }

    @Test
    fun `formulas keep their TeX, once`() {
        val both = """<p>So <span><math alttext="{\displaystyle x^{2}&lt;1}"><mi>x</mi></math>""" +
            """<img class="mwe-math-fallback-image-inline" alt="{\displaystyle x^{2}&lt;1}"></span> holds.</p>"""
        assertEquals("""So \(x^{2}<1\) holds.""", read(both).text)
        val picture = """<p>So <img class="mwe-math-fallback-image-inline" alt="{\displaystyle y}"> and """ +
            """<img class="mwe-math-fallback-image-inline" alt="z"> hold.</p>"""
        assertEquals("""So \(y\) and \(z\) hold.""", read(picture).text)
    }

    @Test
    fun `a page that opens with a heading still has a summary`() {
        val article = read("<h2>English</h2><p>A small animal.</p>")
        assertEquals("== English ==\n\nA small animal.", article.lead)
    }

    @Test
    fun `links are taken once each, up to the limit`() {
        val html = """<p><a href="Dog">dog</a> <a href='Dog'>dogs</a> <a href=Big_bird.html>bird</a> <a href="Fish">fish</a></p>"""
        assertEquals(
            listOf(ZimArticle.Link("Dog", "Dog"), ZimArticle.Link("Big bird", "Big_bird.html")),
            read(html, links = 2).links,
        )
        assertEquals(
            listOf("Dog"),
            read("""<a href="../A/Dog">a</a><a href="../I/b.html">b</a>""", namespaced = true).links.map { it.path },
        )
    }

    @Test
    fun `broken markup is read as far as it goes`() {
        assertEquals("1 < 2 & 3 &nope; &", read("<p>1 < 2 & 3 &nope; &</p>").text)
        assertEquals("One", read("<p>One</p><div class=\"").text)
        assertEquals("One", read("<p>One</p><!-- never ends").text)
        assertEquals("A>B", read("""<p title="a>b">A>B""").text)
        assertEquals("", read("").text)
        assertEquals("", read("<").text.replace("<", ""))
        assertEquals("", read("&#0;&#xD800;&#99999999999;").text.filter { it.code == 0 || it.isSurrogate() })
    }

    @Test
    fun `very long text comes in pieces and loses nothing`() {
        val words = (1..5000).joinToString(" ") { "word$it" }
        val article = read("<p>$words</p>")
        val pieces = article.text.split("\n\n")
        assertTrue(pieces.size > 10)
        assertTrue(pieces.all { it.length <= 3000 })
        assertEquals(words, pieces.joinToString(" "))
        val unbroken = read("<p>" + "🐱".repeat(4000) + "a</p>").text.split("\n\n")
        assertTrue(unbroken.none { it.first().isLowSurrogate() })
    }

    // A fraction of a second each. Read more than once over, they would take minutes.
    @Test(timeout = 120_000)
    fun `pages made to be slow are not`() {
        val size = 1_000_000
        val pieces = listOf(
            "&", "<", "<p", "<!--", "<div class=", "<h2>a</h2>", "<li>", "<br> ", "<svg>", "<a href=\"", "<math>", "<pre> <br>",
            "<h3>a</h3><p>b</p>", "<a b='", "<a title=class=class>",
        )
        for (piece in pieces) {
            read(piece.repeat(size / piece.length))
            read(piece.repeat(size / piece.length) + ">")
        }
    }
}
