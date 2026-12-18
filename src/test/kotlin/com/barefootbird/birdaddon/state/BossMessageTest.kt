package com.barefootbird.birdaddon.state

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class BossMessageTest {
    @Test
    fun `recognises the boss lines`() {
        assertEquals(
            BossMessage.WELCOME,
            BossMessage.of("[BOSS] Thorn: Welcome Adventurers! I am Thorn, the Spirit! And host of the Vegan Trials!")
        )
        assertEquals(BossMessage.BEAR_SPAWNED, BossMessage.of("A Spirit Bear has appeared!"))
        assertEquals(BossMessage.BOW_DROPPED, BossMessage.of("The Spirit Bow has dropped!"))
    }

    @Test
    fun `defeated line is centred with spaces and may be a record`() {
        assertEquals(BossMessage.DEFEATED, BossMessage.of("                    ☠ Defeated Thorn in 02m 13s"))
        assertEquals(BossMessage.DEFEATED, BossMessage.of("  ☠ Defeated Thorn in 01m 58s (NEW RECORD!)"))
    }

    @Test
    fun `ignores players saying the lines`() {
        assertNull(BossMessage.of("Party > [MVP+] Someone: A Spirit Bear has appeared!"))
        assertNull(BossMessage.of("Someone: [BOSS] Thorn: Welcome Adventurers! I am Thorn, the Spirit! And host of the Vegan Trials!"))
        assertNull(BossMessage.of("[BOSS] Thorn: Another wave of the undead is upon us!"))
    }

    @Test
    fun `bow pickup subtitle`() {
        assertTrue(BossMessage.isBowPickup("Someone picked up the Spirit Bow!"))
        assertFalse(BossMessage.isBowPickup("Someone picked up the Spirit Bow"))
    }
}
