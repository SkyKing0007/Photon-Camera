package com.hinnka.mycamera.processor
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.CountDownLatch
fun main(args:Array<String>) {
    val inputs=File(args[0]);val root=File(args[1]);root.mkdirs()
    val core=Iris27064DngDumpCore
    check(core.selectNormal(listOf(30L,10L,20L,40L,50L),30L)==listOf(0,1,4))
    check(core.selectNormal(listOf(10L,20L,30L,40L,50L),10L)==listOf(0,4,2))
    check(core.selectNormal(listOf(1L),1L)==listOf(0))
    check(core.selectNormal(listOf(1L,2L),1L)==listOf(0,1))
    check(runCatching { core.selectNormal(listOf(1L,1L),1L) }.isFailure)
    val groups=(0..1).map { File(inputs,it.toString()) }
    val leases=groups.map { d -> Iris27064DngDumpCore.Lease.open(root,d.listFiles()!!.filter { it.name.endsWith(".raw16") }.sumOf { it.length() }) }
    check(leases[0].id != leases[1].id)
    check(runCatching { Iris27064DngDumpCore.Lease.open(root,4) }.isFailure)
    val executor=Executors.newFixedThreadPool(2);val start=CountDownLatch(1)
    val tasks=groups.mapIndexed { i,d -> executor.submit {
        start.await();val lease=leases[i]
        for (line in File(d,"manifest.tsv").readLines()) {
            val fields=line.split('\t');val original=File(d,fields[0]);val name=original.nameWithoutExtension
            val raw=ByteBuffer.wrap(original.readBytes()).asReadOnlyBuffer()
            val (copy,sha)=lease.stage(name,raw,raw.remaining())
            check(raw.position()==0 && sha==fields[1] && copy.inputStream().use(core::sha)==sha)
            check(runCatching { lease.stage(name,raw,raw.remaining()) }.isFailure)
            check(copy.length()==original.length())
        }
        check(lease.directory.listFiles()!!.size==8)
        println("PASS capture $i ${lease.id}: 8 independent sensor witnesses, source SHA match, duplicate refused")
    } }
    start.countDown();tasks.forEach { it.get() };executor.shutdown()
    check(runCatching { leases[0].stage("bad",ByteBuffer.wrap(byteArrayOf(1)),2) }.isFailure)
    leases.forEach { it.close();it.close() };check(root.listFiles()!!.isEmpty())
    Iris27064DngDumpCore.Lease.open(root,4).use { lease ->
        check(runCatching { lease.stage("../bad",ByteBuffer.wrap(byteArrayOf(1)),1) }.isFailure)
        check(lease.stage("ok",ByteBuffer.wrap(byteArrayOf(1,2,3,4)),4).first.length()==4L)
    }
    println("PASS independent overlap, 16 actual RAW SHA checks, bounded admission, failed stages, cleanup and reuse")
}
