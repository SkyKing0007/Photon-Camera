package com.hinnka.mycamera.processor
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.zip.ZipOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
fun main(args:Array<String>) {
    val root=File(args[0]);root.mkdirs();check(root.listFiles()!!.isEmpty())
    val core=Iris27064DngDumpCore
    val a=Iris27064DngDumpCore.Lease.open(root,4);val b=Iris27064DngDumpCore.Lease.open(root,4)
    a.stage("NORMAL_1",ByteBuffer.wrap(byteArrayOf(1,2,3,4)),4)
    val incomplete=File(b.directory,"archive.partial");incomplete.writeText("not a completed native ZIP")
    val part=File(a.directory,"archive.partial")
    FileOutputStream(part).use { f ->
        ZipOutputStream(f).use { z -> z.putNextEntry(ZipEntry("manifest.json"));z.write("{}".toByteArray());z.closeEntry();z.finish();z.flush();f.fd.sync() }
    }
    check(core.readReady(a.directory)==null)
    check(runCatching { core.sealArchive(a.directory,"wrong.zip",part) }.isFailure)
    val ready=core.sealArchive(a.directory,"IMG_1_${a.id}.zip",part)
    check(core.readReady(a.directory)==ready && !part.exists())
    a.release(true);check(!File(a.directory,"NORMAL_1.raw16").exists())
    check(core.orphanDirectories(root).toSet()==setOf(a.directory,b.directory))
    check(core.readReady(b.directory)==null)
    b.close();check(!b.directory.exists())
    ZipFile(ready.file).use { z -> check(z.getInputStream(z.getEntry("manifest.json")).readBytes().decodeToString()=="{}") }
    ready.file.appendText("bad");check(runCatching { core.readReady(a.directory) }.isFailure)
    check(a.directory.deleteRecursively())
    Iris27064DngDumpCore.Lease.open(root,4).use { check(core.readReady(it.directory)==null) }
    check(root.listFiles()!!.isEmpty())
    println("PASS completed ZIP durable seal, independent interrupted capture, capture-name mismatch rejected, SHA tamper rejected, released slots, clean retry state")
}
