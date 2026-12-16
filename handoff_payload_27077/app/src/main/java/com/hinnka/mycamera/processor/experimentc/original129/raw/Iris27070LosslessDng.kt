package com.hinnka.mycamera.processor.experimentc.original129.raw

import com.hinnka.mycamera.processor.experimentc.lkr2420.TiffFields
import java.io.*
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

/** Diagnostic-only, streaming TIFF/DNG with 16-bit SOF3 predictive JPEG strips.
 * No native DNG writer, gamma table, bit-depth conversion, Bayer binning or image mutation.
 * The RAW spool is packed little endian. A separate reader checks every persisted sample.
 */
internal object Iris27070LosslessDng {
    private const val ROWS = 32
    private const val MAGIC = 0x27070001
    private data class Field(val tag:Int,val type:Int,val count:Int,val bytes:ByteArray)
    private fun le(n:Int)=ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN)
    private fun fields(f:TiffFields)=f.payloads.mapIndexed { i,b ->
        Field(f.descriptors[i*3],f.descriptors[i*3+1],f.descriptors[i*3+2],b.copyOf())
    }
    private fun short(tag:Int,v:Int)=Field(tag,3,1,le(2).putShort(v.toShort()).array())
    private fun long(tag:Int,v:Long)=longs(tag,longArrayOf(v))
    private fun longs(tag:Int,v:LongArray)=Field(tag,4,v.size,le(v.size*4).apply{v.forEach{require(it in 0..0xffffffffL);putInt(it.toInt())}}.array())
    private fun RandomAccessFile.u16(v:Int){write(v and 255);write(v ushr 8 and 255)}
    private fun RandomAccessFile.u32(v:Long){require(v in 0..0xffffffffL);repeat(4){write((v ushr (it*8)).toInt() and 255)}}
    private fun RandomAccessFile.r16()=readUnsignedByte() or (readUnsignedByte() shl 8)
    private fun RandomAccessFile.r32():Long {var v=0L;repeat(4){v=v or (readUnsignedByte().toLong() shl (it*8))};return v}
    private fun RandomAccessFile.ifd(input:List<Field>):Long {
        val list=input.sortedBy{it.tag};check(list.map{it.tag}.distinct().size==list.size)
        if(filePointer%2L!=0L)write(0)
        val start=filePointer;var extra=start+2L+list.size*12L+4L
        u16(list.size)
        for(f in list){u16(f.tag);u16(f.type);u32(f.count.toLong());if(f.bytes.size<=4){write(f.bytes);repeat(4-f.bytes.size){write(0)}}else{u32(extra);extra+=f.bytes.size+(f.bytes.size and 1)}}
        u32(0);for(f in list)if(f.bytes.size>4){write(f.bytes);if(f.bytes.size%2!=0)write(0)}
        return start
    }
    fun writeMetadata(file:File,width:Int,height:Int,main:TiffFields,exif:TiffFields){
        require(width in 2..16384&&height in 2..16384&&width%2==0&&height%2==0)
        FileOutputStream(file).use{fs->DataOutputStream(BufferedOutputStream(fs)).let{out->
            out.writeInt(MAGIC);out.writeInt(width);out.writeInt(height)
            for(list in listOf(fields(main),fields(exif))){out.writeInt(list.size);for(f in list){out.writeInt(f.tag);out.writeInt(f.type);out.writeInt(f.count);out.writeInt(f.bytes.size);out.write(f.bytes)}}
            out.flush();fs.fd.sync()
        }}
    }
    private data class Metadata(val width:Int,val height:Int,val main:List<Field>,val exif:List<Field>)
    private fun metadata(file:File):Metadata=DataInputStream(file.inputStream().buffered()).use{input->
        check(input.readInt()==MAGIC);val w=input.readInt();val h=input.readInt();require(w in 2..16384&&h in 2..16384&&w%2==0&&h%2==0)
        fun list():List<Field>{val n=input.readInt();require(n in 0..256);return List(n){val tag=input.readInt();val type=input.readInt();val count=input.readInt();val size=input.readInt();require(count>0&&size in 1..16*1024*1024&&TiffFields.unitSize(type)*count.toLong()==size.toLong());Field(tag,type,count,ByteArray(size).also(input::readFully))}}
        Metadata(w,h,list(),list()).also{check(input.read()==-1)}
    }
    // Canonical DC Huffman table: two 3-bit, seven 4-bit, eight 5-bit codes.
    // No all-ones code. Symbols are JPEG lossless difference categories 0..16.
    private val counts=intArrayOf(0,0,2,7,8,0,0,0,0,0,0,0,0,0,0,0)
    private val symbols=intArrayOf(3,4,0,1,2,5,6,7,8,9,10,11,12,13,14,15,16)
    private val codes=IntArray(17);private val lengths=IntArray(17)
    init{var code=0;var pos=0;for(l in 1..16){repeat(counts[l-1]){val s=symbols[pos++];codes[s]=code++;lengths[s]=l};code=code shl 1}}
    private class Bits(private val out:ByteArrayOutputStream){
        private var acc=0;private var n=0
        fun put(v:Int,k:Int){if(k==0)return;acc=(acc shl k) or (v and ((1 shl k)-1));n+=k;while(n>=8){n-=8;val b=acc ushr n and 255;out.write(b);if(b==255)out.write(0)}}
        fun end(){if(n!=0)put((1 shl (8-n))-1,8-n)}
    }
    private fun jpeg(raw:ByteArray,w:Int,h:Int):ByteArray {
        val out=ByteArrayOutputStream(raw.size)
        fun marker(v:Int){out.write(255);out.write(v)}
        fun u16(v:Int){out.write(v ushr 8);out.write(v and 255)}
        marker(0xd8);marker(0xc4);u16(2+1+16+17);out.write(0);counts.forEach{out.write(it)};symbols.forEach{out.write(it)}
        marker(0xc3);u16(11);out.write(16);u16(h);u16(w);out.write(1);out.write(1);out.write(0x11);out.write(0)
        marker(0xda);u16(8);out.write(1);out.write(1);out.write(0);out.write(1);out.write(0);out.write(0)
        val bits=Bits(out);var first=32768;var left=32768;var i=0
        for(y in 0 until h)for(x in 0 until w){
            val value=(raw[i].toInt() and 255) or ((raw[i+1].toInt() and 255) shl 8);i+=2
            val predictor=if(x==0)first else left
            val diff=((value-predictor+32768) and 65535)-32768
            val cat=if(diff==0)0 else 32-Integer.numberOfLeadingZeros(kotlin.math.abs(diff))
            bits.put(codes[cat],lengths[cat]);if(cat in 1..15)bits.put(if(diff<0)diff+(1 shl cat)-1 else diff,cat)
            if(x==0)first=value;left=value
        }
        bits.end();marker(0xd9);return out.toByteArray()
    }
    /** Writes and rereads actual DNG strips, including TIFF geometry and compression tags. */
    fun encode(raw:File,meta:File,output:File,checkpoint:()->Unit={}) {
        val m=metadata(meta);val w=m.width;val h=m.height;check(raw.length()==w.toLong()*h*2)
        val n=(h+ROWS-1)/ROWS;val offsets=LongArray(n);val sizes=LongArray(n)
        try{RandomAccessFile(output,"rw").use{f->
            f.setLength(0);f.write(byteArrayOf(73,73,42,0,0,0,0,0))
            DataInputStream(raw.inputStream().buffered()).use{input->
                for(i in 0 until n){checkpoint();val rows=minOf(ROWS,h-i*ROWS);val b=ByteArray(w*rows*2);input.readFully(b);val j=jpeg(b,w,rows);offsets[i]=f.filePointer;sizes[i]=j.size.toLong();f.write(j)};check(input.read()==-1)
            }
            val exif=if(m.exif.isEmpty())emptyList() else listOf(long(34665,f.ifd(m.exif)))
            val mandatory=listOf(long(256,w.toLong()),long(257,h.toLong()),short(258,16),short(259,7),short(262,32803),longs(273,offsets),short(277,1),long(278,ROWS.toLong()),longs(279,sizes),short(284,1),short(339,1))
            val ifd=f.ifd(m.main+mandatory+exif);f.seek(4);f.u32(ifd);f.fd.sync()
        };verify(raw,output,w,h,checkpoint)}catch(t:Throwable){output.delete();throw t}
    }
    private class ReadBits(private val data:ByteArray,private var pos:Int){
        private var n=0;private var b=0
        fun bit():Int{if(n==0){b=data[pos++].toInt() and 255;if(b==255)check(data[pos++].toInt()==0);n=8};return b ushr --n and 1}
        fun bits(k:Int):Int{var v=0;repeat(k){v=(v shl 1) or bit()};return v}
        fun end(){check(pos==data.size-2&&data[pos].toInt() and 255==255&&data[pos+1].toInt() and 255==0xd9)}
    }
    private fun verifyJpeg(j:ByteArray,raw:ByteArray,w:Int,h:Int){
        val b=ByteBuffer.wrap(j).order(ByteOrder.BIG_ENDIAN)
        fun u8()=b.get().toInt() and 255
        fun u16()=b.short.toInt() and 65535
        check(u16()==0xffd8&&u16()==0xffc4&&u16()==36&&u8()==0)
        val table=IntArray(1 shl 6){-1};val cnt=IntArray(16){u8()};var code=0
        for(l in 1..16){repeat(cnt[l-1]){check(l<=5);table[(1 shl l) or code++]=u8()};code=code shl 1}
        check(u16()==0xffc3&&u16()==11&&u8()==16&&u16()==h&&u16()==w&&u8()==1&&u8()==1&&u8()==0x11&&u8()==0)
        check(u16()==0xffda&&u16()==8&&u8()==1&&u8()==1&&u8()==0&&u8()==1&&u8()==0&&u8()==0)
        val bits=ReadBits(j,b.position());var first=32768;var left=32768;var off=0
        for(y in 0 until h)for(x in 0 until w){var key=1;var cat=-1;for(l in 1..5){key=(key shl 1) or bits.bit();cat=table[key];if(cat>=0)break};check(cat>=0);val c=cat
            val d=when(c){0->0;16->-32768;else->{check(c in 1..15);val v=bits.bits(c);if(v<(1 shl (c-1)))v-(1 shl c)+1 else v}}
            val v=((if(x==0)first else left)+d) and 65535
            check(v==(raw[off].toInt() and 255 or ((raw[off+1].toInt() and 255) shl 8))){"DNG RAW sample mismatch $x,$y"};off+=2;if(x==0)first=v;left=v
        };bits.end()
    }
    fun verify(raw:File,dng:File,w:Int,h:Int,checkpoint:()->Unit={}){
        RandomAccessFile(dng,"r").use{f->
            check(f.r16()==0x4949&&f.r16()==42);val ifd=f.r32();check(ifd in 8 until f.length());f.seek(ifd)
            val tags=HashMap<Int,LongArray>();val n=f.r16();check(n in 1..256)
            repeat(n){val tag=f.r16();val type=f.r16();val count=f.r32();val ptr=f.filePointer;val value=f.r32();if(tag in setOf(256,257,258,259,262,273,277,278,279)){
                check(count in 1..16384&&(type==3||type==4));val unit=if(type==3)2 else 4;f.seek(if(count*unit<=4)ptr else value);tags[tag]=LongArray(count.toInt()){if(type==3)f.r16().toLong() else f.r32()};f.seek(ptr+4)
            }}
            fun one(tag:Int)=checkNotNull(tags[tag]).single()
            check(one(256)==w.toLong()&&one(257)==h.toLong()&&one(258)==16L&&one(259)==7L&&one(262)==32803L&&one(277)==1L&&one(278)==ROWS.toLong())
            val offs=checkNotNull(tags[273]);val lens=checkNotNull(tags[279]);check(offs.size==(h+ROWS-1)/ROWS&&lens.size==offs.size)
            DataInputStream(raw.inputStream().buffered()).use{input->for(i in offs.indices){checkpoint();val rows=minOf(ROWS,h-i*ROWS);val b=ByteArray(w*rows*2);input.readFully(b);check(offs[i]>=8&&lens[i] in 1..(b.size*3L+128)&&offs[i]+lens[i]<=ifd);f.seek(offs[i]);val j=ByteArray(lens[i].toInt());f.readFully(j);verifyJpeg(j,b,w,rows)};check(input.read()==-1)}
        }
    }
}
