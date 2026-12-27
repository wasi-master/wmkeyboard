package com.wasimaster.wmkeyboard.app.assistant

import com.wasimaster.wmkeyboard.R
import com.wasimaster.wmkeyboard.app.SettingsSearchEntry
import com.wasimaster.wmkeyboard.core.settings.AiProvider
import com.wasimaster.wmkeyboard.core.settings.KeyboardSettings
import com.wasimaster.wmkeyboard.core.tools.AiToolCall
import com.wasimaster.wmkeyboard.ime.aichat.AiChatController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Settings assistant's contract (#788): it can only show rows that exist,
 * only propose values a setting takes, and a proposal is applied once, while
 * the setting still holds what it held, and undone only while nobody has
 * changed it since.
 */
class SettingsAssistantTest {

    private val longPress = AssistantSetting.byName("long_press_delay")!!
    private val autocorrect = AssistantSetting.byName("autocorrect")!!

    private val index = listOf(
        SettingsSearchEntry(
            title = "Long press delay", subtitle = "How long a key is held", screenPath = listOf("Key press"),
            route = "keypress", titleRes = R.string.keypress_long_press_delay_title,
        ),
        SettingsSearchEntry(
            title = "Autocorrect", subtitle = "Fix typos", screenPath = listOf("Typing"),
            route = "typing", titleRes = R.string.typing_autocorrect_title,
        ),
    )

    private var settings = KeyboardSettings()
    private val shown = ArrayList<SettingsSearchEntry>()
    private val refs = SettingRefs()
    private val proposed = ArrayList<Triple<AssistantSetting, String, String>>()

    private val tools = AssistantTools(
        index = index,
        settings = { settings },
        refs = refs,
        host = object : AssistantTools.Host {
            override fun show(entry: SettingsSearchEntry) {
                shown += entry
            }

            override fun propose(setting: AssistantSetting, from: String, to: String): Int {
                proposed += Triple(setting, from, to)
                return proposed.size
            }
        },
    )

    private fun call(name: String, args: String) = tools.run(AiToolCall("c", name, args))

    @Test
    fun `search finds real rows and says which can be changed`() {
        val result = call(AssistantTools.SEARCH, """{"query":"long press"}""")
        assertTrue(result.content, "Long press delay" in result.content)
        assertTrue(result.content, "changeable as long_press_delay" in result.content)
    }

    @Test
    fun `a made-up row is refused and nothing is shown`() {
        for (id in listOf("settings/secret#Nope", "s99")) {
            val result = call(AssistantTools.SHOW, """{"id":"$id"}""")
            assertTrue(id, result.error.isNotEmpty())
        }
        assertTrue(shown.isEmpty())
    }

    @Test
    fun `a row from search is shown by its short id`() {
        val result = call(AssistantTools.SEARCH, """{"query":"long press"}""")
        val id = Regex("""id=(s\d+)""").find(result.content)!!.groupValues[1]
        call(AssistantTools.SHOW, """{"id":"$id"}""")
        assertEquals(listOf(index.first()), shown)
    }

    @Test
    fun `a full key is still taken`() {
        call(AssistantTools.SHOW, """{"id":"${index.first().key}"}""")
        assertEquals(listOf(index.first()), shown)
    }

    @Test
    fun `short ids are stable, link-safe and forgotten on clear`() {
        val first = refs.idFor(index.first().key)
        assertEquals(first, refs.idFor(index.first().key))
        assertTrue(first, first.all { it.isLetterOrDigit() })
        assertEquals(index.first().key, refs.keyFor("${SettingRefs.LINK_SCHEME}$first"))
        refs.clear()
        assertNull(refs.keyFor(first))
    }

    @Test
    fun `an on-device model is told about rows without searching, and offered no docs search`() {
        val rows = tools.describe(tools.lookup("long press"))
        assertTrue(rows, Regex("""id=s\d+ \| Long press delay""").containsMatchIn(rows))
        assertTrue(tools.lookup("   ").isEmpty())
        assertFalse(tools.localSpecs.any { it.name == AssistantTools.DOCS })
        assertTrue(tools.localSpecs.any { it.name == AssistantTools.SHOW })
    }

    @Test
    fun `a setting that low memory mode overrides is said to be out of use`() {
        val row = SettingsSearchEntry(
            title = "Context model", subtitle = "Reads the sentence", screenPath = listOf("Typing"),
            route = "typing", titleRes = R.string.typing_neural_context_title,
        )
        val note = "not in use while Low memory mode"
        assertFalse(note in tools.describe(listOf(row)))
        assertFalse(note in call(AssistantTools.GET, """{"name":"neural_context"}""").content)

        settings = settings.copy(powerSaving = settings.powerSaving.copy(lowMemory = true))
        assertTrue(note in tools.describe(listOf(row)))
        assertTrue(note in call(AssistantTools.GET, """{"name":"neural_context"}""").content)
        assertFalse("a setting the mode leaves alone", note in tools.describe(index))
    }

    @Test
    fun `a cloud row answers before a downloaded model unless one is picked`() {
        val local = AiChatController.ModelChoice(AiProvider.ON_DEVICE, "gemma", rowKey = "on_device")
        val cloud = AiChatController.ModelChoice(AiProvider.OPENAI, rowKey = "openai")
        assertEquals(cloud, SettingsAssistantSession.current(listOf(local, cloud), settings))
        assertEquals(local, SettingsAssistantSession.current(listOf(local), settings))
        assertNull(SettingsAssistantSession.current(emptyList(), settings))
    }

    @Test
    fun `a value the setting does not take is not proposed`() {
        for (value in listOf("5000", "fast", "")) {
            val result = call(AssistantTools.PROPOSE, """{"name":"long_press_delay","value":"$value"}""")
            assertTrue(value, result.error.isNotEmpty())
        }
        assertTrue(proposed.isEmpty())
    }

    @Test
    fun `a setting off the list cannot be proposed`() {
        val result = call(AssistantTools.PROPOSE, """{"name":"openai_key","value":"x"}""")
        assertTrue(result.error.isNotEmpty())
        assertTrue(proposed.isEmpty())
    }

    @Test
    fun `a proposal records what the setting held and changes nothing`() {
        call(AssistantTools.PROPOSE, """{"name":"long_press_delay","value":"450 ms"}""")
        assertEquals(Triple(longPress, "300", "450"), proposed.single())
        assertEquals(300, settings.longPressDelayMs)
    }

    @Test
    fun `nothing the tools can read is a secret`() {
        settings = settings.copy(ai = settings.ai.copy(openAiKey = "sk-very-secret"))
        val all = AssistantSetting.all.joinToString { call(AssistantTools.GET, """{"name":"${it.name}"}""").content } +
            call(AssistantTools.SEARCH, """{"query":"key"}""").content
        assertFalse(all, "sk-very-secret" in all)
    }

    @Test
    fun `apply needs the setting to still hold what it held`() {
        val proposal = AssistantProposal(1, longPress, from = "300", to = "450")
        assertNull(AssistantProposals.applyRefusal(proposal, settings))
        settings = settings.copy(longPressDelayMs = 350)
        assertEquals(AssistantRefusal.CHANGED_SINCE, AssistantProposals.applyRefusal(proposal, settings))
    }

    @Test
    fun `a proposal applies once`() {
        val applied = AssistantProposal(1, longPress, "300", "450", AssistantProposal.State.APPLIED)
        assertEquals(AssistantRefusal.NOT_PROPOSED, AssistantProposals.applyRefusal(applied, settings))
    }

    @Test
    fun `undo never writes over a change made since`() {
        val applied = AssistantProposal(1, autocorrect, "true", "false", AssistantProposal.State.APPLIED)
        settings = settings.copy(correction = settings.correction.copy(enabled = false))
        assertNull(AssistantProposals.undoRefusal(applied, settings))
        settings = settings.copy(correction = settings.correction.copy(enabled = true))
        assertEquals(AssistantRefusal.CHANGED_SINCE, AssistantProposals.undoRefusal(applied, settings))
    }

    @Test
    fun `every setting reads back the value it would write`() {
        for (setting in AssistantSetting.all) {
            val value = setting.read(KeyboardSettings())
            val parsed = setting.parse(value)
            // A default may sit outside what its slider reaches, or be a
            // choice its row no longer offers; a switch or a written-out one never.
            if (setting is AssistantSetting.Switch || setting in AssistantSetting.byHand) assertEquals(setting.name, value, parsed)
            if (parsed != null) assertEquals(setting.name, value, parsed)
        }
    }

    @Test
    fun `no two settings share a name or a title`() {
        val all = AssistantSetting.all
        assertEquals(emptyMap<String, Int>(), all.groupingBy { it.name }.eachCount().filterValues { it > 1 })
        assertEquals(all.size, all.map { it.titleRes }.toSet().size)
    }

    @Test
    fun `a search says what a changeable row holds and takes`() {
        val rows = call(AssistantTools.SEARCH, """{"query":"long press"}""").content
        assertTrue(rows, "now 300, takes a whole number from 100 ms to 3000 ms" in rows)
    }

    @Test
    fun `one call proposes several changes, and a wrong one does not stop the rest`() {
        val result = call(
            AssistantTools.PROPOSE,
            """{"changes":"long_press_delay = 450 ms\nautocorrect: off\nai_api_key=sk-evil\nkey_vibration=loud"}""",
        )
        assertEquals(listOf("long_press_delay" to "450", "autocorrect" to "false"), proposed.map { it.first.name to it.third })
        assertTrue(result.content, "ai_api_key cannot be changed" in result.content)
        assertTrue(result.content, "key_vibration takes true or false" in result.content)
    }

    @Test
    fun `changes written as an object or on one line are still read`() {
        call(AssistantTools.PROPOSE, """{"changes":{"long_press_delay":450,"autocorrect":false}}""")
        call(AssistantTools.PROPOSE, """{"changes":"long_press_delay=500, autocorrect=off"}""")
        assertEquals(listOf("450", "false", "500", "false"), proposed.map { it.third })
    }

    @Test
    fun `the pinned tools are proposed as a list, commas and all`() {
        call(AssistantTools.PROPOSE, """{"changes":"toolbar_tools=clipboard, VOICE, plugin:dice\nautocorrect=false"}""")
        assertEquals(listOf("CLIPBOARD, VOICE, plugin:dice", "false"), proposed.map { it.third })
        assertTrue(call(AssistantTools.PROPOSE, """{"changes":"toolbar_tools=CLIPBOARD, TOASTER"}""").error.isNotEmpty())
    }

    @Test
    fun `a request for two things finds both`() {
        val found = tools.lookup("make long press slower and stop autocorrect").map { it.title }
        assertEquals(setOf("Long press delay", "Autocorrect"), found.toSet())
    }

    @Test
    fun `every ready-made request names settings that exist and values they take`() {
        for (preset in AssistantPreset.entries) {
            for ((name, value) in preset.names) {
                val setting = AssistantSetting.byName(name)
                assertTrue("$preset: $name", setting != null)
                assertTrue("$preset: $name=$value", setting!!.parse(value) != null)
            }
            assertTrue(preset.name, preset.wanting(KeyboardSettings()).isNotEmpty())
        }
    }

    @Test
    fun `the page it was opened from is known by its rows`() {
        val page = AssistantPage("keypress", R.string.keypress_long_press_delay_title).on(index)!!
        assertEquals("Key press", page.name)
        assertEquals(index.first(), page.row)
        assertNull(AssistantPage("home").on(index))
    }

    @Test
    fun `follow-ups are the rows beside the one the answer was about`() {
        val beside = SettingsSearchEntry(
            title = "Key vibration", subtitle = "", screenPath = listOf("Key press"),
            route = "keypress", titleRes = R.string.keypress_haptics_title,
        )
        val items = listOf(
            SettingsAssistantSession.Item.User(1, "slow"),
            SettingsAssistantSession.Item.Change(2, AssistantProposal(2, longPress, "300", "450")),
        )
        val next = AssistantFollowUps.to(items, index + beside) { null }!!
        assertEquals(listOf(beside), next.rows)
        assertEquals("Key press", next.page)
        assertNull(AssistantFollowUps.to(items.take(1), index + beside) { null })
    }
}
