package dev.tnxport.android

import android.media.AudioAttributes
import android.media.SoundPool

/** The app's sound effects (res/raw, made by tools/make_sounds.py). Played with the game's audio, not over it. */
object Sounds {
    private val pool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build())
        .build()

    private val ids = HashMap<Int, Int>()

    private fun load(res: Int): Int = ids.getOrPut(res) { pool.load(App.instance, res, 1) }

    /** Loads every sound up front, so the first unlock plays at once. */
    fun preload() {
        listOf(R.raw.unlock_bronze, R.raw.unlock_silver, R.raw.unlock_gold, R.raw.unlock_platinum,
            R.raw.ui_tap, R.raw.ui_open, R.raw.ui_reset).forEach { load(it) }
    }

    private fun play(res: Int, vol: Float) {
        val v = vol * Prefs.soundVolume / 100f
        if (v > 0f) pool.play(load(res), v, v, 1, 0, 1f)
    }

    fun unlock(tier: String) {
        if (!Prefs.unlockSounds) return
        play(when (tier.lowercase()) {
            "platinum" -> R.raw.unlock_platinum
            "gold" -> R.raw.unlock_gold
            "silver" -> R.raw.unlock_silver
            else -> R.raw.unlock_bronze
        }, 1f)
    }

    fun tap() { if (Prefs.uiSounds) play(R.raw.ui_tap, 0.5f) }
    fun open() { if (Prefs.uiSounds) play(R.raw.ui_open, 0.6f) }
    fun reset() { if (Prefs.uiSounds) play(R.raw.ui_reset, 0.8f) }
}
