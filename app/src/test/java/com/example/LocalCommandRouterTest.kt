package com.example

import com.example.device.LocalCommandRouter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class LocalCommandRouterTest {

    @Test
    fun `parses Hindi and English flashlight commands`() {
        val onCmd = LocalCommandRouter.parse("Flashlight ON karo")
        assertNotNull(onCmd)
        assertEquals("TORCH_ON", onCmd?.actionType)

        val offCmd = LocalCommandRouter.parse("टॉर्च बंद कर दो")
        assertNotNull(offCmd)
        assertEquals("TORCH_OFF", offCmd?.actionType)
    }

    @Test
    fun `parses app launch commands`() {
        val yt = LocalCommandRouter.parse("Open YouTube")
        assertEquals("OPEN_APP", yt?.actionType)
        assertEquals("YouTube", yt?.target)

        val wa = LocalCommandRouter.parse("WhatsApp chalao")
        assertEquals("OPEN_APP", wa?.actionType)
        assertEquals("WhatsApp", wa?.target)
    }

    @Test
    fun `parses alarm and timer commands`() {
        val alarm = LocalCommandRouter.parse("Alarm 6:30 lagao")
        assertEquals("SET_ALARM", alarm?.actionType)
        assertEquals("06:30", alarm?.target)

        val timer = LocalCommandRouter.parse("5 min timer lagao")
        assertEquals("SET_TIMER", timer?.actionType)
        assertEquals("300", timer?.target)
    }

    @Test
    fun `parses dial and whatsapp commands`() {
        val call = LocalCommandRouter.parse("Call 9876543210")
        assertEquals("DIAL_NUMBER", call?.actionType)
        assertEquals("9876543210", call?.target)

        val wa = LocalCommandRouter.parse("WhatsApp message bhejo Hello dost")
        assertEquals("SEND_WHATSAPP", wa?.actionType)
    }

    @Test
    fun `returns null for general conversational questions`() {
        val chat = LocalCommandRouter.parse("Mere paise kaise bachaye?")
        assertNull(chat)
    }
}
