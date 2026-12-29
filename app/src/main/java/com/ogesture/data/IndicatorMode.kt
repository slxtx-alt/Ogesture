package com.ogesture.data

/** What the gesture indicators are drawn as. Stored by name. */
enum class IndicatorMode {
    /** A bar at the bottom, back arrows at the sides. */
    NORMAL,

    /** Stars of David that turn with the drag. */
    ISRAEL,

    /** A halo shining up from below the bottom edge, ornate crosses that swing in from the sides. */
    HOLY,

    /** 666 at the bottom, pentagrams that turn with the drag at the sides. */
    EVIL;

    companion object {
        fun fromName(name: String?): IndicatorMode = entries.firstOrNull { it.name == name } ?: NORMAL
    }
}
