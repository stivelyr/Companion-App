package com.alva.companion.protocol

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The codec must be byte-compatible with the original app's generateCommand /
 * generateSingleCommand: AES-128-CBC, key = aesKey, IV = tftKey, PKCS7, base64,
 * with the "16_byte_for_skip" prefix only on login/disconnect frames.
 *
 * Key material below is a synthetic in-test pattern, not a real secret.
 */
class AlvaCodecTest {

    // Synthetic 16-byte patterns: aesKey = 0x00..0xEF, tftKey = 0x01..0x10.
    private val aesKey = (0 until 16).joinToString("") { "%02x".format(it * 17) }
    private val tftKey = (1..16).joinToString("") { "%02x".format(it) }

    @Test
    fun `login frame decrypts back to skip prefix plus marker`() {
        val frame = AlvaCodec.loginFrame(aesKey, tftKey)
        val cipherBytes = java.util.Base64.getDecoder().decode(frame)
        val plain = AlvaCodec.decode(cipherBytes, aesKey, tftKey)
        assertEquals(":sec_login:", plain)
    }

    @Test
    fun `disconnect frame decrypts back to marker`() {
        val frame = AlvaCodec.disconnectFrame(aesKey, tftKey)
        val cipherBytes = java.util.Base64.getDecoder().decode(frame)
        assertEquals(":sec_disconnect:", AlvaCodec.decode(cipherBytes, aesKey, tftKey))
    }

    @Test
    fun `command frame round trips through command prefix`() {
        val frame = AlvaCodec.commandFrame("getgps", aesKey, tftKey)
        val cipherBytes = java.util.Base64.getDecoder().decode(frame)
        val plain = AlvaCodec.decode(cipherBytes, aesKey, tftKey)
        assertEquals("@sms_run:getgps", plain)
    }

    @Test
    fun `ciphertext is block aligned`() {
        val login = java.util.Base64.getDecoder().decode(AlvaCodec.loginFrame(aesKey, tftKey))
        val cmd = java.util.Base64.getDecoder().decode(AlvaCodec.commandFrame("getgps", aesKey, tftKey))
        assertEquals(0, login.size % 16)
        assertEquals(0, cmd.size % 16)
        assertTrue(login.size >= 32) // prefix + marker = 27 bytes -> 2 blocks
        assertTrue(cmd.size >= 16) // @sms_run:getgps = 15 bytes -> 1 block
    }

    @Test
    fun `response parser splits marker and body`() {
        val parsed = CommandMap.parseResponse("OK@getgps,55.6761,12.5683,0,0")
        assertEquals("OK", parsed.marker)
        assertTrue(parsed.ok)
        assertEquals("getgps,55.6761,12.5683,0,0", parsed.body)
    }

    @Test
    fun `error response is marked not ok`() {
        val parsed = CommandMap.parseResponse("ERR@getgps")
        assertNotNull(parsed)
        assertTrue(!parsed.ok)
    }

    @Test
    fun `short keys are rejected`() {
        var threw = false
        try {
            AlvaCodec.loginFrame("001122", tftKey)
        } catch (e: IllegalArgumentException) {
            threw = true
        }
        assertTrue(threw)
    }
}
