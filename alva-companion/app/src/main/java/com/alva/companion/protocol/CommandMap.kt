package com.alva.companion.protocol

import java.util.Locale

/**
 * Command map and response parsers recovered from the decompiled bundle
 * (generateCommand / generateSingleCommand). Each command writes an encrypted
 * base64 string; the device answers with an encrypted base64 response whose
 * plain text starts with a marker like "OK@" / "ERR@" and raw FMB AVL fields.
 */
object CommandMap {

    enum class Kind { LOGIN, DISCONNECT, READ, WRITE, ACTION }

    data class Command(
        val id: String,
        val label: String,
        val wire: String,
        val kind: Kind,
        val description: String,
    )

    val all: List<Command> = listOf(
        Command("gps", "GPS position", "getgps", Kind.READ, "Latest fix: latitude, longitude, speed, heading"),
        Command("battery", "Battery", "getbatt", Kind.READ, "External voltage and battery level"),
        Command("io", "IO elements", "getio", Kind.READ, "Digital/analog inputs: ignition, power, movement"),
        Command("gnss", "GNSS details", "getgnss", Kind.READ, "Satellite count and fix status"),
        Command("gsm", "GSM info", "getgsm", Kind.READ, "Signal strength, operator, cell info"),
        Command("record", "Record savetime", "getrecord", Kind.READ, "Current record save period"),
        Command("time", "Device time", "gettime", Kind.READ, "Tracker clock and GMT offset"),
        Command("ver", "Firmware version", "getver", Kind.READ, "Device model and firmware build"),
        Command("getaxle", "Accelerometer", "getaxle", Kind.READ, "Accelerometer configuration and tilt state"),
        Command("security", "Security jtag", "getsecurity", Kind.READ, "JTAG/security flag"),
        Command("reboot", "Reboot device", "reboot", Kind.ACTION, "Soft reboot of the tracker"),
        Command("led", "LED indicator off", "setled off", Kind.WRITE, "Turn the status LED off"),
        Command("quality", "SMS quality", "getsmsq", Kind.READ, "SMS sending quality parameters"),
        Command("sleep", "Sleep mode", "getsleep", Kind.READ, "Current sleep/online schedule"),
    )

    fun byId(id: String): Command? = all.firstOrNull { it.id == id }

    /** Parse a decrypted response like "OK@getgps,55.6761,12.5683,0,0" */
    data class Parsed(val marker: String, val body: String, val ok: Boolean)

    fun parseResponse(plain: String): Parsed {
        val marker = plain.substringBefore('@').uppercase(Locale.US).take(4)
        val body = plain.substringAfter('@', missingDelimiterValue = "")
        return Parsed(marker = marker, body = body, ok = marker == "OK")
    }
}
