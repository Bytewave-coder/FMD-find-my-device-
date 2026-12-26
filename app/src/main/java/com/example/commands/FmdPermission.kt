package com.example.commands

/**
 * Bitmask for encoding fine-grained, per-command permissions into a Long.
 */
enum class FmdPermission(val bit: Long, val label: String) {
    HELP(1L shl 0, "Help"),
    BLUETOOTH(1L shl 1, "Bluetooth"),
    CAMERA(1L shl 2, "Camera"),
    DELETE(1L shl 3, "Delete (Wipe)"),
    FLASH(1L shl 4, "Flashlight"),
    GPS(1L shl 5, "Location toggle"),
    LOCATE(1L shl 6, "Locate"),
    LOCK(1L shl 7, "Lock"),
    NO_DISTURB(1L shl 8, "Do Not Disturb"),
    RING(1L shl 9, "Ring"),
    RINGER_MODE(1L shl 10, "Ringer mode"),
    STATS(1L shl 11, "Network stats"),
    BLUETOOTH_SCAN(1L shl 12, "Bluetooth scan"),
    STOLEN(1L shl 13, "Stolen Mode"),
    SCREENSHOT(1L shl 14, "Screenshot"),
    PITBULL(1L shl 15, "Pitbull (Full Report)");

    companion object {
        const val NONE = 0L
        val ALL: Long = entries.fold(0L) { acc, p -> acc or p.bit }
        val DEFAULT: Long = NONE
            .addPermission(HELP)
            .addPermission(FLASH)
            .addPermission(LOCATE)
            .addPermission(RING)
            .addPermission(STOLEN)
            .addPermission(PITBULL)
    }
}

fun Long.hasPermission(p: FmdPermission): Boolean = (this and p.bit) != 0L
fun Long.addPermission(p: FmdPermission): Long = this or p.bit
fun Long.removePermission(p: FmdPermission): Long = this and p.bit.inv()
fun Long.setPermission(p: FmdPermission, enabled: Boolean): Long =
    if (enabled) addPermission(p) else removePermission(p)
fun Long.togglePermission(p: FmdPermission): Long = this xor p.bit
fun Long.enabledPermissionLabels(): List<String> =
    FmdPermission.entries.filter { hasPermission(it) }.map { it.label }
