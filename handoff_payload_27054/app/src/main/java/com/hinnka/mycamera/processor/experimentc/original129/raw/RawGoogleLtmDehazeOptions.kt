package com.hinnka.mycamera.processor.experimentc.original129.raw

data class RawGoogleLtmDehazeOptions(
    val dehazeStrength: Float = 1f,
    val dhaStrength: Float = 1f,
) {
    val dehazeEnabled: Boolean get() = dehazeStrength > 0f
    val dhaEnabled: Boolean get() = dhaStrength > 0f

    companion object {
        val DEFAULT = RawGoogleLtmDehazeOptions()
    }
}
