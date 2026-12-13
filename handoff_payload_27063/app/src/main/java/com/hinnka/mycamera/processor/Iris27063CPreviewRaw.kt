package com.hinnka.mycamera.processor

import android.app.ActivityManager
import android.content.Context
import android.graphics.ImageFormat
import android.graphics.Rect
import android.media.Image
import com.hinnka.mycamera.processor.experimentc.original129.utils.DirectBufferAllocator
import java.nio.ByteBuffer

/** A single packed RAW lease. No HAL Image or Plane is retained in the rolling ring. */
class Iris27063CPreviewRaw private constructor(
    val timestamp: Long, val width: Int, val height: Int,
    val cropLeft: Int, val cropTop: Int, val packedWidth: Int, val packedHeight: Int,
    val byteCount: Long, private val memory: Iris26989CRawMemory,
) : AutoCloseable {
    private var closed = false
    val format: Int get() = ImageFormat.RAW_SENSOR
    val cropRect: Rect get() = Rect(cropLeft, cropTop, cropLeft + packedWidth, cropTop + packedHeight)
    @Synchronized fun readOnly(): ByteBuffer {
        check(!closed)
        return memory.readOnly()
    }
    @Synchronized override fun close() {
        if (closed) return
        closed = true
        try { memory.close() } finally { Iris26989CRawMemory.release(byteCount) }
    }
    companion object {
        /** Called only by the active reader callback; always closes its acquired Image. */
        @JvmStatic fun copyAndClose(image: Image, context: Context): Iris27063CPreviewRaw {
            var reserved = 0L
            var memory: Iris26989CRawMemory? = null
            var result: Iris27063CPreviewRaw? = null
            try {
                require(image.format == ImageFormat.RAW_SENSOR && image.timestamp > 0 && image.planes.size == 1)
                val crop = image.cropRect
                val plane = image.planes.single()
                Iris26972CDonorSabreGpuRawIngress.validate(Iris26972CDonorSabreGpuRawIngress.Plane(
                    plane.buffer, image.width, image.height, plane.rowStride, plane.pixelStride,
                    crop.left, crop.top, crop.width(), crop.height()))
                val bytes = crop.width().toLong() * crop.height() * 2L
                val activity = checkNotNull(context.getSystemService(ActivityManager::class.java))
                val info = ActivityManager.MemoryInfo(); activity.getMemoryInfo(info)
                val budget = minOf(8L * 1024 * 1024 * 1024,
                    (info.availMem - info.threshold - 256L * 1024 * 1024).coerceAtLeast(0L))
                require(!info.lowMemory)
                Iris26989CRawMemory.reserve(bytes, budget); reserved = bytes
                memory = Iris26989CRawMemory.copy(plane.buffer, plane.rowStride, crop.left, crop.top,
                    crop.width(), crop.height(), DirectBufferAllocator::allocateNative, DirectBufferAllocator::freeNative)
                result = Iris27063CPreviewRaw(image.timestamp, image.width, image.height,
                    crop.left, crop.top, crop.width(), crop.height(), bytes, checkNotNull(memory))
                memory = null; reserved = 0L
                return checkNotNull(result)
            } finally {
                try { image.close() } catch (failure: Throwable) {
                    result?.close(); throw failure
                } finally {
                    try { memory?.close() } finally { if (reserved > 0L) Iris26989CRawMemory.release(reserved) }
                }
            }
        }
    }
}
