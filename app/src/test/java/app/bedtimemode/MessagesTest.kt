package app.bedtimemode

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MessagesTest {
    @Test fun groupChats() {
        assertTrue(Messages.isGroup(flag = true, conversation = "Family", sender = "Mum"))
        assertTrue(Messages.isGroup(flag = false, conversation = "Family", sender = "Mum"))
    }

    @Test fun oneToOneChats() {
        assertFalse(Messages.isGroup(flag = false, conversation = null, sender = "Mum"))
        assertFalse(Messages.isGroup(flag = false, conversation = "mum", sender = "Mum"))
        assertFalse(Messages.isGroup(flag = false, conversation = "", sender = null))
    }

    @Test fun unsavedNumbers() {
        assertTrue(Messages.looksLikeNumber("+65 8123 4567"))
        assertFalse(Messages.looksLikeNumber("Mum"))
        assertFalse(Messages.looksLikeNumber("Order 12345678"))
        assertFalse(Messages.looksLikeNumber("995"))
    }
}
