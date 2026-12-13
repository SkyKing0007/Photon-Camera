package com.hinnka.mycamera.processor

import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.UUID
import java.util.Properties
import java.util.concurrent.Semaphore

/** No Camera2 or GPU ownership here. Independently staged sensor bytes are immutable. */
internal object Iris27064DngDumpCore {
    const val MAX_CAPTURE_BYTES = 1536L * 1024 * 1024
    const val MIN_FREE_BYTES = 512L * 1024 * 1024
    private val slots = Semaphore(2)
    private val spaceLock = Any()
    private var reservedSpace = 0L
    private const val ARCHIVE_OVERHEAD = 64L * 1024 * 1024
    fun selectNormal(timestamps: List<Long>, reference: Long): List<Int> {
        require(timestamps.isNotEmpty() && timestamps.distinct().size == timestamps.size && reference == timestamps.first())
        val order = timestamps.indices.sortedBy { timestamps[it] }
        val keep = linkedSetOf(0, order.first(), order.last())
        while (keep.size < minOf(3, timestamps.size)) {
            val next = order.filterNot { it in keep }.maxByOrNull { i ->
                keep.minOf { j -> kotlin.math.abs(timestamps[i] - timestamps[j]) }
            } ?: error("NORMAL witness selection")
            keep.add(next)
        }
        return keep.toList()
    }
    fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it.toInt() and 255) }
    fun sha(input: InputStream): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val bytes = ByteArray(256 * 1024)
        while (true) { val n = input.read(bytes); if (n < 0) break; if (n > 0) digest.update(bytes, 0, n) }
        return hex(digest.digest())
    }
    // A completed native ZIP is recoverable without Camera2 objects. Do not
    // mark partial DNG conversion as recoverable: original metadata is volatile.
    data class Ready(val name: String, val sha: String, val file: File)
    private val validId = Regex("27064-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}")
    private fun validName(dir: File, name: String) = validId.matches(dir.name) &&
        name.matches(Regex("[A-Za-z0-9][A-Za-z0-9_. ()-]*\\.zip")) && name.endsWith("_${dir.name}.zip")
    fun sealArchive(dir: File, name: String, partial: File): Ready {
        require(validName(dir,name) && partial == File(dir,"archive.partial") && partial.isFile)
        val file = File(dir,"archive.zip")
        check(!file.exists() && !File(dir,"ready.properties").exists())
        val digest = partial.inputStream().use(::sha)
        check(partial.renameTo(file))
        val tmp = File(dir,"ready.partial")
        FileOutputStream(tmp).use { out ->
            Properties().apply { setProperty("name",name); setProperty("sha256",digest) }.store(out,null)
            out.fd.sync()
        }
        check(tmp.renameTo(File(dir,"ready.properties")))
        return Ready(name,digest,file)
    }
    fun readReady(dir: File): Ready? {
        val marker = File(dir,"ready.properties")
        if (!marker.isFile) return null
        val fields = Properties().apply { marker.inputStream().use { load(it) } }
        val name = checkNotNull(fields.getProperty("name")); val digest = checkNotNull(fields.getProperty("sha256"))
        val file = File(dir,"archive.zip")
        check(validName(dir,name) && digest.matches(Regex("[0-9a-f]{64}")) && file.isFile)
        check(file.inputStream().use(::sha) == digest) { "interrupted diagnostic archive hash mismatch" }
        return Ready(name,digest,file)
    }
    fun orphanDirectories(root: File): List<File> = root.listFiles()?.filter { it.isDirectory && validId.matches(it.name) } ?: emptyList()
    class Lease private constructor(val directory: File, val id: String, private val bytes: Long, private val reserved: Long): AutoCloseable {
        private var closed = false
        private var used = 0L
        @Synchronized fun stage(name: String, raw: ByteBuffer, expected: Int): Pair<File, String> {
            check(!closed && name.matches(Regex("[A-Za-z0-9_-]+")) && raw.remaining() == expected && expected > 0 && used + expected <= bytes)
            val file = File(directory, "$name.raw16")
            check(!file.exists())
            val part = File(directory, "$name.partial")
            check(part.createNewFile())
            try {
                val digest = MessageDigest.getInstance("SHA-256")
                val source = raw.asReadOnlyBuffer()
                val chunk = ByteArray(minOf(256 * 1024, expected))
                FileOutputStream(part).use { out ->
                    while(source.hasRemaining()) {
                        val count = minOf(source.remaining(), chunk.size)
                        source.get(chunk, 0, count); digest.update(chunk, 0, count); out.write(chunk, 0, count)
                    }
                    out.fd.sync()
                }
                check(part.length() == expected.toLong() && part.renameTo(file))
                used += expected
                return file to hex(digest.digest())
            } finally { part.delete() }
        }
        @Synchronized override fun close() = release(false)
        @Synchronized fun release(keepReady: Boolean) {
            if (closed) return
            closed = true
            try {
                if (keepReady && File(directory,"ready.properties").isFile) {
                    // RAW copies are redundant after a sealed native ZIP exists.
                    directory.listFiles()?.filter { it.name.endsWith(".raw16") }?.forEach { check(it.delete()) }
                } else check(directory.deleteRecursively()) { "diagnostic scratch cleanup failed" }
            } finally { synchronized(spaceLock) { reservedSpace -= reserved }; slots.release() }
        }
        companion object {
            fun open(root: File, bytes: Long): Lease {
                require(bytes in 1..MAX_CAPTURE_BYTES)
                check(slots.tryAcquire()) { "diagnostic queue full (two captures); no archive created" }
                var dir: File? = null
                var reserved = 0L
                try {
                    check(root.isDirectory || root.mkdirs())
                    // RAW, sealed ZIP and provider copy temporarily coexist. Reserve using the
                    // actual capture size, not the theoretical largest capture.
                    synchronized(spaceLock) {
                        val required = 3 * bytes + 2 * ARCHIVE_OVERHEAD
                        check(root.usableSpace >= reservedSpace + required + MIN_FREE_BYTES) { "diagnostic scratch space unavailable" }
                        reservedSpace += required; reserved = required
                    }
                    val id = "27064-${UUID.randomUUID()}"
                    dir = File(root,id)
                    check(dir.mkdir())
                    return Lease(dir,id,bytes,reserved)
                } catch (t: Throwable) { dir?.deleteRecursively(); synchronized(spaceLock) { reservedSpace -= reserved }; slots.release(); throw t }
            }
        }
    }
}
