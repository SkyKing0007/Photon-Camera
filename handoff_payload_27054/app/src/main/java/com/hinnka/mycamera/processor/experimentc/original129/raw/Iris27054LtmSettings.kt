package com.hinnka.mycamera.processor.experimentc.original129.raw

import com.particlesdevs.photoncamera.app.PhotonCamera
import com.particlesdevs.photoncamera.settings.SettingsManager

/** C Photo OFF only; read once per capture. */
internal data class Iris27054LtmSettings(val maxHdrRatio: Float, val options: RawGoogleLtmDehazeOptions) {
    companion object {
        fun freeze(): Iris27054LtmSettings {
            val p = PhotonCamera.getSettingsManagerStatic() ?: return Iris27054LtmSettings(9.8f, RawGoogleLtmDehazeOptions.DEFAULT)
            val scope = SettingsManager.SCOPE_GLOBAL
            val ratio = p.getString(scope, "pref_iris_google_ltm_ratio", "9.8")?.toFloatOrNull()?.takeIf { it.isFinite() } ?: 9.8f
            // Existing toggle values are stored as strings "0"/"1"; both remain valid strengths.
            fun strength(key: String): Float = p.getString(scope, key, "1.00")
                ?.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(0f, 1f) ?: 1f
            return Iris27054LtmSettings(ratio.coerceIn(1f, 20f), RawGoogleLtmDehazeOptions(
                strength("pref_iris_google_ltm_dehaze"), strength("pref_iris_google_ltm_dha")))
        }
    }
}

/** Host adaptation of the donor optional timing interface; preserves compute call boundaries. */
internal class Iris27054LtmTiming
internal inline fun <T> Iris27054LtmTiming?.cpu(label: String, block: () -> T): T = block()
internal inline fun <T> Iris27054LtmTiming?.compute(label: String, block: () -> T): T = block()
