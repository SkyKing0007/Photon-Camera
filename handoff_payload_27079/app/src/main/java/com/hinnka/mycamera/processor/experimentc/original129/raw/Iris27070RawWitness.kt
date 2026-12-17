package com.hinnka.mycamera.processor.experimentc.original129.raw

import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CaptureResult
import android.hardware.camera2.params.ColorSpaceTransform
import android.os.Build
import com.hinnka.mycamera.processor.experimentc.Iris26975COriginalRawBurst
import com.hinnka.mycamera.processor.experimentc.lkr2420.TiffFields
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest

/** Freeze exact capture-owned RAW bytes and per-frame physical DNG tags before the spool lease ends. */
internal object Iris27070RawWitness {
    fun stage(dir:File,i:Int,f:Iris26975COriginalRawBurst.Frame,ch:CameraCharacteristics,orientation:Int,reference:Boolean):JSONObject {
        val m=f.metadata;val result=f.physicalCaptureResult
        check(result.get(CaptureResult.SENSOR_TIMESTAMP)==m.sensorTimestampNs)
        check(result.get(CaptureResult.SENSOR_EXPOSURE_TIME)==m.exposureTimeNs)
        check(result.get(CaptureResult.SENSOR_SENSITIVITY)==m.sensitivityIso)
        val role=f.auxiliaryRole27020?.name?:"NORMAL"
        val stem="raw_%02d_%s_%d".format(java.util.Locale.ROOT,i,role,m.frameNumber)
        val raw=File(dir,"$stem.raw");val metadata=File(dir,"$stem.meta")
        val digest=MessageDigest.getInstance("SHA-256")
        val buffer=f.raw16();val chunk=ByteArray(256*1024)
        check(java.nio.ByteOrder.nativeOrder()==java.nio.ByteOrder.LITTLE_ENDIAN)
        raw.outputStream().use{out->while(buffer.hasRemaining()){val n=minOf(chunk.size,buffer.remaining());buffer.get(chunk,0,n);out.write(chunk,0,n);digest.update(chunk,0,n)};out.fd.sync()}
        check(raw.length()==f.rawByteCount.toLong())
        val main=TiffFields();val exif=TiffFields()
        val phase=arrayOf(intArrayOf(0,1,1,2),intArrayOf(1,0,2,1),intArrayOf(1,2,0,1),intArrayOf(2,1,1,0))[m.cfaPattern]
        val indices=arrayOf(intArrayOf(0,1,2,3),intArrayOf(1,0,3,2),intArrayOf(2,3,0,1),intArrayOf(3,2,1,0))[m.cfaPattern]
        val black=m.copyCanonicalBlackForAudit();val noise=m.copyCanonicalNoiseForAudit()
        main.bytes(50706,byteArrayOf(1,4,0,0));main.bytes(50707,byteArrayOf(1,1,0,0));main.ascii(50708,"${Build.MODEL}-${m.physicalCameraId}")
        main.ascii(271,Build.BRAND);main.ascii(272,Build.MODEL);main.ascii(305,"Iris 27070 diagnostic")
        main.ascii(270,"capture=${dir.name} role=$role frame=${m.frameNumber} timestamp=${m.sensorTimestampNs}")
        main.shorts(274,when(orientation){90->6;180->3;270->8;else->1})
        main.shorts(33421,2,2);main.bytes(33422,phase.map{it.toByte()}.toByteArray());main.bytes(50710,byteArrayOf(0,1,2));main.shorts(50711,1)
        main.shorts(50713,2,2);main.rationals(50714,DoubleArray(4){black[indices[it]].toDouble()});main.longs(50717,m.sensorWhiteLevel)
        main.rationals(50718,doubleArrayOf(1.0,1.0))
        val active=ch.get(CameraCharacteristics.SENSOR_INFO_PRE_CORRECTION_ACTIVE_ARRAY_SIZE)
        val l=((active?.left?:f.cropLeft)-f.cropLeft).coerceIn(0,f.rawWidth-1);val t=((active?.top?:f.cropTop)-f.cropTop).coerceIn(0,f.rawHeight-1)
        val r=((active?.right?:f.cropLeft+f.rawWidth)-f.cropLeft).coerceIn(l+1,f.rawWidth);val b=((active?.bottom?:f.cropTop+f.rawHeight)-f.cropTop).coerceIn(t+1,f.rawHeight)
        main.longs(50829,t,l,b,r);main.longs(50719,0,0);main.longs(50720,r-l,b-t)
        fun rationalTags(fields:TiffFields,tag:Int,type:Int,values:List<android.util.Rational>){
            val bytes=java.nio.ByteBuffer.allocate(values.size*8).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            for(v in values){check(v.denominator>0&& (type==10||v.numerator>=0));bytes.putInt(v.numerator).putInt(v.denominator)}
            fields.tag(tag,type,bytes.array())
        }
        fun matrix(tag:Int,v:ColorSpaceTransform?){if(v!=null)rationalTags(main,tag,10,List(9){v.getElement(it%3,it/3)})}
        matrix(50721,ch.get(CameraCharacteristics.SENSOR_COLOR_TRANSFORM1));matrix(50722,ch.get(CameraCharacteristics.SENSOR_COLOR_TRANSFORM2))
        matrix(50723,ch.get(CameraCharacteristics.SENSOR_CALIBRATION_TRANSFORM1));matrix(50724,ch.get(CameraCharacteristics.SENSOR_CALIBRATION_TRANSFORM2))
        matrix(50964,ch.get(CameraCharacteristics.SENSOR_FORWARD_MATRIX1));matrix(50965,ch.get(CameraCharacteristics.SENSOR_FORWARD_MATRIX2))
        ch.get(CameraCharacteristics.SENSOR_REFERENCE_ILLUMINANT1)?.let{main.shorts(50778,it.toInt())};ch.get(CameraCharacteristics.SENSOR_REFERENCE_ILLUMINANT2)?.let{main.shorts(50779,it.toInt())}
        result.get(CaptureResult.SENSOR_NEUTRAL_COLOR_POINT)?.let{rationalTags(main,50728,5,it.toList())}
        val gcd=java.math.BigInteger.valueOf(m.exposureTimeNs).gcd(java.math.BigInteger.valueOf(1_000_000_000L)).toLong()
        val n=m.exposureTimeNs/gcd;val d=1_000_000_000L/gcd
        check(n in 1..0xffffffffL&&d in 1..0xffffffffL)
        exif.tag(33434,5,java.nio.ByteBuffer.allocate(8).order(java.nio.ByteOrder.LITTLE_ENDIAN).putInt(n.toInt()).putInt(d.toInt()).array());exif.shorts(34855,m.sensitivityIso.coerceAtMost(65535));exif.undefined(36864,"0231".toByteArray())
        result.get(CaptureResult.LENS_APERTURE)?.let{exif.rationals(33437,doubleArrayOf(it.toDouble()))};result.get(CaptureResult.LENS_FOCAL_LENGTH)?.let{exif.rationals(37386,doubleArrayOf(it.toDouble()))}
        Iris27070LosslessDng.writeMetadata(metadata,f.rawWidth,f.rawHeight,main,exif)
        val json=JSONObject().put("captureId",dir.name).put("name","$stem.dng").put("rawFile",raw.name).put("tagFile",metadata.name).put("reference",reference).put("role",role).put("physicalCameraId",m.physicalCameraId).put("frameNumber",m.frameNumber).put("timestampNs",m.sensorTimestampNs).put("exposureNs",m.exposureTimeNs).put("iso",m.sensitivityIso).put("width",f.rawWidth).put("height",f.rawHeight).put("sensorWidth",f.sensorWidth).put("sensorHeight",f.sensorHeight).put("cropLeft",f.cropLeft).put("cropTop",f.cropTop).put("cfa",m.cfaPattern).put("white",m.sensorWhiteLevel).put("black",JSONArray(black.toList())).put("wb",JSONArray(m.copyCanonicalWbForAudit().toList())).put("shotNoise",JSONArray(noise.first.toList())).put("readNoise",JSONArray(noise.second.toList())).put("rollingShutterNs",m.rollingShutterSkewNs).put("rawSha256",digest.digest().joinToString(""){"%02x".format(it)})
        result.get(CaptureResult.STATISTICS_LENS_SHADING_CORRECTION_MAP)?.let{map->val gains=FloatArray(map.gainFactorCount);map.copyGainFactors(gains,0);json.put("lensShadingWidth",map.columnCount).put("lensShadingHeight",map.rowCount).put("lensShading",JSONArray(gains.toList()))}
        return json
    }
}
