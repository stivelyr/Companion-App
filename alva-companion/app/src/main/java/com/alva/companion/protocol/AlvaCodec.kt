package com.alva.companion.protocol

import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Wire codec for the Teltonika FMB-style tracker GATT protocol as used by the
 * ALVA customer app (com.electra.customer.app): AES-128-CBC with the paired
 * aesKey, fixed IV = tftKey, output is base64 of "16_byte_for_skip" + ciphertext
 * for login/disconnect frames and base64 of ciphertext alone for commands.
 */
object AlvaCodec {

    private const val SKIP_PREFIX = "16_byte_for_skip"
    private const val MARKER_LOGIN = ":sec_login:"
    private const val MARKER_DISCONNECT = ":sec_disconnect:"
    private const val CMD_PREFIX = "@sms_run:"

    private fun cipher(keyHex: String, ivHex: String, encrypt: Boolean): Cipher {
        val key = keyHex.hexToBytes()
        val iv = ivHex.hexToBytes()
        require(key.size == 16) { "aesKey must be 16 bytes (32 hex chars), got ${key.size}" }
        require(iv.size == 16) { "tftKey must be 16 bytes (32 hex chars), got ${iv.size}" }
        val c = Cipher.getInstance("AES/CBC/PKCS5Padding")
        c.init(if (encrypt) Cipher.ENCRYPT_MODE else Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        return c
    }

    private fun encrypt(plain: String, keyHex: String, ivHex: String): ByteArray =
        cipher(keyHex, ivHex, encrypt = true).doFinal(plain.toByteArray(Charsets.US_ASCII))

    private fun decrypt(data: ByteArray, keyHex: String, ivHex: String): String {
        val plain = cipher(keyHex, ivHex, encrypt = false).doFinal(data)
        return plain.toString(Charsets.US_ASCII)
    }

    /** Encrypted base64 login frame; includes the skip prefix. */
    fun loginFrame(keyHex: String, ivHex: String): String {
        val payload = SKIP_PREFIX + MARKER_LOGIN
        return Base64.getEncoder().encodeToString(encrypt(payload, keyHex, ivHex))
    }

    /** Encrypted base64 disconnect frame; includes the skip prefix. */
    fun disconnectFrame(keyHex: String, ivHex: String): String {
        val payload = SKIP_PREFIX + MARKER_DISCONNECT
        return Base64.getEncoder().encodeToString(encrypt(payload, keyHex, ivHex))
    }

    /** Encrypted base64 command frame for an @sms_run command. */
    fun commandFrame(command: String, keyHex: String, ivHex: String): String {
        val payload = CMD_PREFIX + command.removePrefix(CMD_PREFIX)
        return Base64.getEncoder().encodeToString(encrypt(payload, keyHex, ivHex))
    }

    /**
     * Decrypt a notification from the device. Returns the plain text marker or
     * command response, or null when it is not a recognised frame.
     */
    fun decode(notification: ByteArray, keyHex: String, ivHex: String): String? {
        val text = try {
            decrypt(notification, keyHex, ivHex)
        } catch (e: Exception) {
            return null
        }
        return when {
            text.contains(MARKER_LOGIN) -> MARKER_LOGIN
            text.contains(MARKER_DISCONNECT) -> MARKER_DISCONNECT
            else -> text
        }
    }

    private fun String.hexToBytes(): ByteArray {
        require(length % 2 == 0) { "hex string must have even length" }
        return ByteArray(length / 2) { i ->
            substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }
}
