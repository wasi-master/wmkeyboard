package com.wasimaster.wmkeyboard.ime.wmnotes

import org.junit.Assert.assertEquals
import org.junit.Test

class NotesWireTest {
    /** The line in WM Notes' BRIDGES.md, which WM Notes' NotesWireTest reads too; a change on one side breaks both. */
    @Test fun theWireMatchesTheContract() {
        assertEquals(
            "1|com.wasimaster.wmkeyboard.notes|com.wasimaster.wmnotes.keyboard|com.wasimaster.wmnotes.api|com.wasimaster.wmnotes|" +
                "com.wasimaster.wmkeyboard|com.wasimaster.wmnotes.files|status|snapshot|apply|attachment|attachment_put|ai_config|" +
                "read_image|appearance|list|search|get|save|append|task_toggle|tags|undo|state|v|code|values|since|base|upserts|" +
                "removes|name|uri|id|index|text|ok|off|error|unknown_call|untrusted|stale|invalid|too_large|not_found|no_text|" +
                "failed|locked|ask|none|once|follow|100000|200|16|40|200|12582912",
            NotesWire.GOLDEN,
        )
    }
}
