package com.hinnka.mycamera.processor.experimentc.original129.gallery

import android.graphics.Bitmap

/** ab5238bc9e26de0a7aa37abeaa2902fde4e8dec1 direct-descriptor native export.
 * The legacy pinned path-based JNI signatures remain unchanged. */
internal object Iris27008JpegFdNative {
    val available: Boolean by lazy { runCatching { System.loadLibrary("iris27008cjpeg") }.isSuccess }
    external fun writeNative(bitmap: Bitmap, outputFd: Int, quality: Int, icc: ByteArray?, exif: ByteArray?): Long
    external fun writeJpegRNative(base: Bitmap, gainmap: Bitmap, outputFd: Int, quality: Int,
        gainmapQuality: Int, icc: ByteArray?, exif: ByteArray?, gamut: Int,
        ratioMin: FloatArray, ratioMax: FloatArray, gamma: FloatArray, epsilonSdr: FloatArray,
        epsilonHdr: FloatArray, displayRatioSdr: Float, displayRatioHdr: Float, useBaseColorSpace: Boolean): Long
    external fun isJpegRNative(path: String): Boolean
}
