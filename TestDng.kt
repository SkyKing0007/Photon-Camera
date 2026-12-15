package com.hinnka.mycamera.processor.experimentc.original129.raw
import com.hinnka.mycamera.processor.experimentc.lkr2420.TiffFields
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
fun main(args:Array<String>){
 val dir=File(args[0]).apply{mkdirs()};val rng=java.util.Random(27070);val w=args.getOrNull(1)?.toInt()?:128;val h=args.getOrNull(2)?.toInt()?:70
 val b=ByteBuffer.allocate(w*h*2).order(ByteOrder.LITTLE_ENDIAN)
 repeat(w*h){val v=when(it%7){0->0;1->32768;2->65535;3->32767;else->rng.nextInt(65536)};b.putShort(v.toShort())}
 val raw=File(dir,"raw.bin").apply{writeBytes(b.array())};val meta=File(dir,"meta.bin");val dng=File(dir,"test.dng")
 val fields=TiffFields().apply{bytes(50706,byteArrayOf(1,4,0,0));bytes(50707,byteArrayOf(1,1,0,0));shorts(33421,2,2);bytes(33422,byteArrayOf(0,1,1,2));bytes(50710,byteArrayOf(0,1,2));shorts(50711,1);longs(50717,65535);ascii(50708,"Test 27070");ascii(270,"capture=27070-1-00000000-0000-0000-0000-000000000001 role=NORMAL frame=1 timestamp=10");rationals(50728,doubleArrayOf(1.0,1.0,1.0));srationals(50721,DoubleArray(9){if(it%4==0)1.0 else 0.0});shorts(50778,21)}
 val exif=TiffFields().apply{rationals(33434,doubleArrayOf(.01));shorts(34855,100)}
 Iris27070LosslessDng.writeMetadata(meta,w,h,fields,exif);Iris27070LosslessDng.encode(raw,meta,dng);println("PASS raw sample roundtrip ${dng.length()} bytes")
 val corrupt=File(dir,"bad.dng");dng.copyTo(corrupt,true);java.io.RandomAccessFile(corrupt,"rw").use{it.seek(80);it.write(255);it.write(255)};check(runCatching{Iris27070LosslessDng.verify(raw,corrupt,w,h)}.isFailure);println("PASS corruption rejection")
}
