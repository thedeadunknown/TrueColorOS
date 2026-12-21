package com.truecoloros.app.data

object AodSettings {
    const val MASTER_KEY = "Setting_AodState"
    const val MASTER_PARTIAL = "1"
    const val MASTER_FULL = "2"
    const val LOCAL_KEY = "Setting_AodState_Local"
    const val PANORAMIC_KEY = "panoramic_aod_enable"
    const val ALL_DAY_KEY = "oplus_keyguard_panoramic_aod_all_day_support"

    data class Entry(
        val key: String,
        val title: String,
        val summary: String,
        val enabledValue: String,
    )

    val entries: List<Entry> = listOf(
        Entry(MASTER_KEY, "AOD master switch", "1 = partial screen, 2 = full screen.", MASTER_PARTIAL),
        Entry(LOCAL_KEY, "Local AOD state", "The device-local copy of the AOD switch.", MASTER_PARTIAL),
        Entry("Setting_AodUserEnergySavingSet", "Energy saving override", "Clears the battery-saving block on AOD.", "0"),
        Entry(PANORAMIC_KEY, "Panoramic AOD", "Enables the panoramic always-on experience.", MASTER_PARTIAL),
        Entry("oplus_keyguard_panoramic_aod_support", "Panoramic support", "Unlocks panoramic AOD support on the lock screen.", MASTER_PARTIAL),
        Entry(ALL_DAY_KEY, "All-day support", "Keeps panoramic AOD available all day.", MASTER_PARTIAL),
        Entry("oplus_keyguard_workshop_aod_support", "Workshop AOD support", "Unlocks workshop AOD support on the lock screen.", MASTER_PARTIAL),
    )

    fun masterValue(fullScreen: Boolean): String = if (fullScreen) MASTER_FULL else MASTER_PARTIAL

    /**
     * Keys written when AOD is enabled: the master switch carries the partial/full
     * choice, while the panoramic trio only follows the all-day switch.
     */
    fun enablePairs(fullScreen: Boolean, allDay: Boolean = true): List<Pair<String, String>> =
        entries.map { entry ->
            val value = when (entry.key) {
                MASTER_KEY -> masterValue(fullScreen)
                ALL_DAY_KEY -> if (allDay) "1" else "0"
                else -> entry.enabledValue
            }
            entry.key to value
        }

    val disablePairs: List<Pair<String, String>> = entries.map { it.key to "0" }
}

object AnimSettings {
    const val PROP_KEY = "persist.sys.oplus.anim_level"

    enum class Level(
        val value: String,
        val title: String,
        val shortName: String,
        val summary: String,
        val heroFooter: String,
    ) {
        FLAGSHIP(
            value = "1",
            title = "Level 1 · Flagship",
            shortName = "Flagship",
            summary = "Full real-time Gaussian blur and flagship system animations.",
            heroFooter = "Full blur and flagship animations",
        ),
        MIDRANGE(
            value = "2",
            title = "Level 2 · Midrange",
            shortName = "Midrange",
            summary = "Balanced transitions with lighter blur layers.",
            heroFooter = "Balanced animations and lighter blur",
        ),
        LOW_END(
            value = "3",
            title = "Level 3 · Low end",
            shortName = "Low end",
            summary = "Minimal animations and opaque surfaces without live blur.",
            heroFooter = "Minimal animations without live blur",
        );

        companion object {
            fun fromValue(raw: String?): Level? = entries.firstOrNull { it.value == raw?.trim() }
        }
    }
}
