package com.hinnka.mycamera.processor.experimentc.original129.processor

/** LMv2 physical sensor profiles, bjzhou c27fb432 / 1.29.2.3. Never classify by crop or zoom. */
enum class PhotonSensorSizeGroup(
    internal val coherence: Float,
    internal val spectrumScale: Float,
    internal val lumaScale: Float,
    internal val fineChromaScale: Float,
    internal val coarseChromaScale: Float,
    internal val sharpenMainGainScale: Float,
    internal val sharpenContrastAmount: Float,
    internal val middleBandHighSnrMainGain: Float,
) {
    SMALL(0.05f, 1f, 0.203125f, 3f, 1f, 1.375f, 0.453125f, 0.20f),
    MEDIUM(3f, 1.125f, 0.203125f, 8f, 3f, 1.125f, 0.40625f, 0.25f),
    LARGE(3f, 0.5f, 0.15625f, 2f, 0.75f, 0.875f, 0.453125f, 0.15f);

    companion object {
        internal fun fromPhysicalSize(widthMm: Float, heightMm: Float): PhotonSensorSizeGroup? {
            if (widthMm <= 0f || heightMm <= 0f) return null
            val area = widthMm * heightMm
            if (!area.isFinite() || area <= 0f) return null
            return when {
                area >= 90f -> LARGE
                area >= 40f -> MEDIUM
                else -> SMALL
            }
        }
        // Upstream fresh RAWmax capture uses LARGE when physical size is unavailable.
        internal fun forCapture(widthMm: Float, heightMm: Float): PhotonSensorSizeGroup =
            fromPhysicalSize(widthMm, heightMm) ?: LARGE
    }
}
