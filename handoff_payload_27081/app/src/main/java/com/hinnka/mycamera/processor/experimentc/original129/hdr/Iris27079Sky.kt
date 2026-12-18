package com.hinnka.mycamera.processor.experimentc.original129.hdr

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import org.tensorflow.lite.Interpreter
import java.nio.*
import kotlin.math.*
import android.graphics.Bitmap
import com.hinnka.mycamera.processor.experimentc.original129.utils.LargeDirectBuffer
import com.hinnka.mycamera.processor.experimentc.original129.utils.PLog

/** One Photo only. No scene, model outputs or camera buffers retained between captures. */
internal class Iris27079Sky(private val pixels:IntBuffer, private val w:Int, private val h:Int,
                           private val asset:(String)->ByteArray) {
    private val n=384
    private fun smooth(lo:Float,hi:Float,v:Float):Float {
        val t=((v-lo)/(hi-lo)).coerceIn(0f,1f)
        return t*t*(3f-2f*t)
    }

    // Area integration in RGB8 before model-specific normalization. Native RGBA is little endian.
    private fun sample(tw:Int,th:Int,l:Int=0,t:Int=0,r:Int=w,b:Int=h):FloatArray {
        val dst=FloatArray(tw*th*3)
        val dx=(r-l).toDouble()/tw
        val dy=(b-t).toDouble()/th
        for(y in 0 until th) for(x in 0 until tw){
            val x0=l+x*dx
            val x1=min(r.toDouble(),l+(x+1)*dx)
            val y0=t+y*dy
            val y1=min(b.toDouble(),t+(y+1)*dy)
            var red=0.0
            var green=0.0
            var blue=0.0
            for(j in y0.toInt() until ceil(y1).toInt()){
                val height=min(j+1.0,y1)-max(j.toDouble(),y0)
                for(i in x0.toInt() until ceil(x1).toInt()){
                    val a=height*(min(i+1.0,x1)-max(i.toDouble(),x0))
                    val c=pixels[j*w+i]
                    red+=a*(c and 255)
                    green+=a*((c ushr 8) and 255)
                    blue+=a*((c ushr 16) and 255)
                }
            }
            val k=3*(y*tw+x)
            dst[k]=round(red/(dx*dy)).toFloat()
            dst[k+1]=round(green/(dx*dy)).toFloat()
            dst[k+2]=round(blue/(dx*dy)).toFloat()
        }
        return dst
    }

    private fun run(name:String,tw:Int,th:Int,x:FloatArray):Map<String,FloatArray> {
        val env=OrtEnvironment.getEnvironment()
        val results=mutableMapOf<String,FloatArray>()
        OrtSession.SessionOptions().use { opt ->
            opt.setIntraOpNumThreads(2)
            opt.setInterOpNumThreads(1)
            env.createSession(asset("$name.onnx"),opt).use { session ->
                OnnxTensor.createTensor(env,FloatBuffer.wrap(x),longArrayOf(1,3,th.toLong(),tw.toLong())).use { input ->
                    session.run(mapOf(session.inputNames.single() to input)).use { out ->
                        for (key in session.outputNames) {
                            val buf=(out.get(key).get() as OnnxTensor).floatBuffer
                            val a=FloatArray(buf.remaining())
                            buf.get(a)
                            require(a.all { it.isFinite() })
                            results[key]=a
                        }
                    }
                }
            }
        }
        return results
    }

    // A 5x5 opening followed by 8-connected component support in both networks.
    private fun consensus():FloatArray? {
        val rgb=sample(n,n)
        val size=n*n
        val mu=floatArrayOf(.485f,.456f,.406f)
        val sd=floatArrayOf(.229f,.224f,.225f)
        val x=FloatArray(size*3){ (rgb[it%size*3+it/size]/255f-mu[it/size])/sd[it/size] }
        val a=run("sky",n,n,x).values.single()
        val low=rgb.minOrNull()!!
        val factor=255f/max(1f,rgb.maxOrNull()!!-low)
        for(i in x.indices)x[i]=(rgb[i%size*3+i/size]-low)*factor
        val b=run("cloud",n,n,x).values.single()
        for(i in a.indices)a[i]=min(a[i],b[i])
        val core=BooleanArray(size)
        for(i in a.indices){
            if(a[i]<=.98f)continue
            val y=i/n
            val x0=max(0,i%n-2)
            val x1=min(n-1,i%n+2)
            val y0=max(0,y-2)
            val y1=min(n-1,y+2)
            var keep=true
            loop@ for(j in y0..y1)for(k in x0..x1)if(a[j*n+k]<=.98f){keep=false;break@loop}
            if(keep)for(j in y0..y1)for(k in x0..x1)core[j*n+k]=true
        }
        val queue=IntArray(size)
        fun visit(strict:Boolean):Int {
            val seen=BooleanArray(size)
            fun ok(i:Int)=!seen[i] && (if(strict)core[i] else a[i]>.27f)
            var peak=0
            for(i in a.indices){
                if(!ok(i))continue
                var head=0
                var tail=1
                var seeds=0
                queue[0]=i
                seen[i]=true
                while(head<tail){
                    val v=queue[head++]
                    if(core[v])seeds++
                    for(y in max(0,v/n-1)..min(n-1,v/n+1))for(xx in max(0,v%n-1)..min(n-1,v%n+1)){
                        val k=y*n+xx
                        if(ok(k)){seen[k]=true;queue[tail++]=k}
                    }
                }
                peak=max(peak,seeds)
                if(!strict && seeds<size*.0005)for(k in 0 until tail)a[queue[k]]=0f
            }
            return peak
        }
        if(visit(true)<size*.005)return null
        visit(false)
        for(i in a.indices)a[i]=smooth(.27f,.91f,a[i])
        return a
    }

    private data class Face(val x:Float,val y:Float,val w:Float,val h:Float,val score:Float)
    private val scale=1024.0/max(w,h)
    private val tw=max(1,round(w*scale/32).toInt())*32
    private val th=max(1,round(h*scale/32).toInt())*32
    private fun faces(tw:Int=this.tw,th:Int=this.th,rgb:FloatArray=sample(tw,th),threshold:Float=.6f):List<Face>{
        val size=tw*th
        val out=run("face",tw,th,FloatArray(3*size){rgb[it%size*3+2-it/size]})
        val all=ArrayList<Face>()
        for(s in intArrayOf(8,16,32)){
            val cls=out.getValue("cls_$s")
            val obj=out.getValue("obj_$s")
            val box=out.getValue("bbox_$s")
            require(cls.size==size/(s*s))
            for(i in cls.indices){
                val score=sqrt(cls[i].coerceIn(0f,1f)*obj[i].coerceIn(0f,1f))
                if(score<threshold)continue
                val ww=exp(box[4*i+2])*s
                val hh=exp(box[4*i+3])*s
                val x=(i%(tw/s)+box[4*i])*s-ww*.5f
                val y=(i/(tw/s)+box[4*i+1])*s-hh*.5f
                all.add(Face(x,y,ww,hh,score))
            }
        }
        val kept=ArrayList<Face>()
        for(f in all.sortedByDescending{it.score}){
            if(kept.none { g ->
                val inter=max(0f,min(f.x+f.w,g.x+g.w)-max(f.x,g.x))*max(0f,min(f.y+f.h,g.y+g.h)-max(f.y,g.y))
                inter>.3f*(f.w*f.h+g.w*g.h-inter)
            })kept.add(f)
        }
        return kept
    }

    private fun protection():FloatArray {
        val detected=faces()
        require(detected.size<=24) // For dense crowds bypass the entire optional sky pass.
        val block=BooleanArray(tw*th)
        val model=asset("skin.tflite")
        val buf=ByteBuffer.allocateDirect(model.size).order(ByteOrder.nativeOrder())
        buf.put(model).rewind()
        Interpreter(buf,Interpreter.Options().apply { setNumThreads(2) }).use { net ->
            val input=ByteBuffer.allocateDirect(256*256*12).order(ByteOrder.nativeOrder())
            val output=ByteBuffer.allocateDirect(256*256*24).order(ByteOrder.nativeOrder())
            fun segment(l:Int,u:Int,r:Int,d:Int){
                if(l>=r || u>=d)return
                val rgb=sample(256,256,round(l*w.toDouble()/tw).toInt(),round(u*h.toDouble()/th).toInt(),
                    round(r*w.toDouble()/tw).toInt(),round(d*h.toDouble()/th).toInt())
                input.clear()
                for(v in rgb)input.putFloat(v/127.5f-1f)
                input.rewind()
                output.clear()
                net.run(input,output)
                output.rewind()
                val logits=output.asFloatBuffer()
                val human=BooleanArray(256*256)
                for(i in human.indices){
                    var best=0
                    for(c in 0..5){
                        val v=logits[i*6+c]
                        require(v.isFinite())
                        if(v>logits[i*6+best])best=c
                    }
                    human[i]=best in 1..4 // hair, exposed body, face, clothing
                }
                for(y in u until d)for(x in l until r)
                    if(human[(y-u)*256/(d-u)*256+(x-l)*256/(r-l)])block[y*tw+x]=true
            }
            segment(0,0,tw,th)
            for(f in detected){
                if(f.h<th*.14f)segment(max(0,(f.x-3*f.w).toInt()),max(0,(f.y-f.h).toInt()),
                    min(tw,(f.x+4*f.w).toInt()),min(th,(f.y+7*f.h).toInt()))
                for(y in max(0,(f.y-.35f*f.h).toInt())..min(th-1,(f.y+1.35f*f.h).toInt()))
                    for(x in max(0,(f.x-.3f*f.w).toInt())..min(tw-1,(f.x+1.3f*f.w).toInt()))block[y*tw+x]=true
            }
        }
        // Elliptic dilation and two-pass 5x5 chamfer distance, with feathering outside the guard.
        val dist=FloatArray(tw*th){100f}
        for(i in block.indices)if(block[i])for(d in -5..5){
            val y=i/tw+d
            if(y !in 0 until th)continue
            val r=round(sqrt((25-d*d).toDouble())).toInt()
            for(x in max(0,i%tw-r)..min(tw-1,i%tw+r))dist[y*tw+x]=0f
        }
        for(sign in intArrayOf(1,-1))for(j in dist.indices){
            val i=if(sign==1)j else dist.lastIndex-j
            val x=i%tw
            val y=i/tw
            if(dist[i]==0f)continue
            fun relax(dx:Int,dy:Int,c:Float){
                if(x+sign*dx in 0 until tw && y+sign*dy in 0 until th)
                    dist[i]=min(dist[i],dist[i+sign*(dy*tw+dx)]+c)
            }
            relax(-1,0,1f)
            relax(0,-1,1f)
            for(k in -1..1 step 2){
                relax(k,-1,1.4f)
                relax(2*k,-1,2.1969f)
                relax(k,-2,2.1969f)
            }
        }
        for(i in dist.indices)dist[i]=smooth(1f,9f,dist[i])
        return dist
    }

    private fun interpolate(a:FloatArray,width:Int,height:Int,x:Float,y:Float):Float{
        val xx=x.coerceIn(0f,width-1f)
        val yy=y.coerceIn(0f,height-1f)
        val l=xx.toInt()
        val r=min(width-1,l+1)
        val t=yy.toInt()
        val b=min(height-1,t+1)
        val u=xx-l
        val v=yy-t
        return (a[t*width+l]*(1-u)+a[t*width+r]*u)*(1-v)+(a[b*width+l]*(1-u)+a[b*width+r]*u)*v
    }

    private fun blur(a:FloatArray,tmp:FloatArray,width:Int,height:Int){
        fun reflect(i:Int,n:Int)=when { i<0 -> -1-i; i>=n -> 2*n-1-i; else -> i }
        for(y in 0 until height){
            val start=y*width
            var sum=0.0
            for(k in -10..10)sum+=a[start+reflect(k,width)]
            for(x in 0 until width){
                tmp[start+x]=(sum/21).toFloat()
                sum+=a[start+reflect(x+11,width)].toDouble()-a[start+reflect(x-10,width)]
            }
        }
        val sums=DoubleArray(width)
        for(k in -10..10){
            val j=reflect(k,height)*width
            for(x in 0 until width)sums[x]+=tmp[j+x].toDouble()
        }
        for(y in 0 until height){
            val enter=reflect(y+11,height)*width
            val leave=reflect(y-10,height)*width
            for(x in 0 until width){
                a[y*width+x]=(sums[x]/21).toFloat()
                sums[x]+=tmp[enter+x].toDouble()-tmp[leave+x]
            }
        }
    }

    private fun guide(c:Int)=.12f*(c and 255)+.32f*((c ushr 8) and 255)+.56f*((c ushr 16) and 255)

    // Two 21x21 box filters with a full overlap plus one bilinear tap across strips.
    private var portraitWeights:FloatArray?=null
    fun mask():ByteArray?{
        if(w<64 || h<64 || w%2!=0 || h%2!=0)return null
        val sky=consensus() ?: return null
        val allow=protection()
        portraitWeights=allow
        val result=ByteArray(w*h)
        val cols=w/2
        val rows=h/2
        val size=cols*170
        val mean=FloatArray(size)
        val matte=FloatArray(size)
        val slope=FloatArray(size)
        val variance=FloatArray(size)
        val tmp=FloatArray(size)
        var active=false
        for(start in 0 until rows step 128){
            val end=min(start+128,rows)
            val y0=max(0,start-21)
            val count=min(rows,end+21)-y0
            for(y in 0 until count)for(x in 0 until cols){
                val j=(y+y0)*2*w+x*2
                val p=pixels[j]
                val q=pixels[j+1]
                val r=pixels[j+w]
                val s=pixels[j+w+1]
                fun avg(bits:Int)=(((p ushr bits) and 255)+((q ushr bits) and 255)+
                    ((r ushr bits) and 255)+((s ushr bits) and 255)+2)/4
                val g=.12f*avg(0)+.32f*avg(8)+.56f*avg(16)
                val a=interpolate(sky,n,n,(x+.5f)*n/cols-.5f,(y+y0+.5f)*n/rows-.5f)
                val k=y*cols+x
                mean[k]=g
                matte[k]=a
                slope[k]=g*a
                variance[k]=g*g
            }
            blur(mean,tmp,cols,count)
            blur(matte,tmp,cols,count)
            blur(slope,tmp,cols,count)
            blur(variance,tmp,cols,count)
            for(k in 0 until count*cols){
                slope[k]=(slope[k]-mean[k]*matte[k])/(32f+max(0f,variance[k]-mean[k]*mean[k]))
                matte[k]-=slope[k]*mean[k]
            }
            blur(slope,tmp,cols,count)
            blur(matte,tmp,cols,count)
            for(y in start*2 until end*2)for(x in 0 until w){
                val xx=x*.5f-.25f
                val yy=y*.5f-.25f-y0
                val i=y*w+x
                val value=interpolate(slope,cols,count,xx,yy)*guide(pixels[i])+interpolate(matte,cols,count,xx,yy)
                if(value<=.12f)continue
                val alpha=smooth(.12f,.86f,value)*interpolate(allow,tw,th,(x+.5f)*tw/w-.5f,(y+.5f)*th/h-.5f)
                val weight=round(alpha*255f).toInt()
                if(weight>0){result[i]=weight.toByte();active=true}
            }
        }
        return if(active)result else null
    }

    fun blend(mask:ByteArray,trial:IntBuffer,start:Int,length:Int){
        for(j in 0 until length){
            val i=start+j
            val a=mask[i].toInt() and 255
            if(a==0)continue
            val src=pixels[i]
            val dst=trial[j]
            fun channel(bits:Int)=((((src ushr bits) and 255)*(255-a)+((dst ushr bits) and 255)*a+127)/255) shl bits
            pixels.put(i,(src and -16777216) or channel(0) or channel(8) or channel(16))
        }
    }

    // Operate on a private copy until both passes complete.
    fun finish27081(pre:Bitmap,scene:Bitmap?,sky:ByteArray?):Boolean {
        try {
            val buf=LargeDirectBuffer.allocate(w.toLong()*h*4L,"27081 staged SDR") ?: return false
            try {
                val out=buf.order(ByteOrder.LITTLE_ENDIAN).asIntBuffer()
                out.put(pixels.duplicate())
                out.position(0)
                val stage=Iris27079Sky(out,w,h,asset)
                val light=scene!=null && stage.lights(pre,scene,sky)
                val color=stage.color()
                if(light || color)pixels.duplicate().put(out)
                return light || color
            } finally {LargeDirectBuffer.free(buf)}
        } catch(e:Exception){PLog.w("Iris27079Sky","27081 preserved baseline: $e")}
          catch(e:LinkageError){PLog.w("Iris27079Sky","27081 runtime unavailable: $e")}
          catch(e:OutOfMemoryError){PLog.w("Iris27079Sky","27081 memory unavailable")}
        return false
    }
    private fun pack(old:Int,r:Float,g:Float,b:Float):Int =
        (old and -16777216) or round(r).toInt().coerceIn(0,255) or
        (round(g).toInt().coerceIn(0,255) shl 8) or (round(b).toInt().coerceIn(0,255) shl 16)
    private fun median(a:IntArray,n:Int):Float {
        java.util.Arrays.sort(a,0,n)
        return .5f*(a[(n-1)/2]+a[n/2])
    }
    private fun color():Boolean {
        val cols=480
        val rows=640
        val n=cols*rows
        val rgb=sample(cols,rows)
        val mask=FloatArray(n)
        val first=IntArray(n)
        val second=IntArray(n)
        var portrait=false
        for(f in faces(cols,rows,rgb,.70f)){
            if(min(f.w,f.h)<10f)continue
            var count=0
            for(y in max(0,(f.y+.25f*f.h).toInt()) until min(rows,(f.y+.85f*f.h).toInt()))
                for(x in max(0,(f.x+.25f*f.w).toInt()) until min(cols,(f.x+.85f*f.w).toInt())){
                    val i=3*(y*cols+x)
                    val r=rgb[i];val g=rgb[i+1];val b=rgb[i+2]
                    if(r>g+12 && g>=b-8){
                        first[count]=(r-g).toInt()
                        second[count++]=(r-b).toInt()
                    }
                }
            if(count<24)continue
            val strength=smooth(54f,80f,median(first,count))*smooth(65f,102f,median(second,count))
            if(strength<=0f)continue
            portrait=true
            for(y in 0 until rows)for(x in 0 until cols){
                val dx=(x-f.x-.48f*f.w)/f.w
                val dy=(y-f.y-.53f*f.h)/(1.12f*f.h)
                val i=y*cols+x
                mask[i]=max(mask[i],strength*(1-smooth(.31f,1.04f,dx*dx+dy*dy)))
            }
        }
        var neutral=0
        var warm=0
        for(i in rgb.indices step 3){
            val r=rgb[i];val g=rgb[i+1];val b=rgb[i+2]
            if(abs(g-r)<16 && abs(g-b)<16 && g>160 && g<244){
                first[neutral]=(g-r).toInt()
                second[neutral++]=(g-b).toInt()
            }
            if(g>b+32 && r>g+6 && r<240 && g>52)warm++
        }
        val cast=if(neutral<=256)0f else smooth(.025f,.11f,neutral.toFloat()/n)*
            smooth(2f,7f,median(first,neutral))*smooth(1f,4f,median(second,neutral))*
            smooth(.03f,.11f,warm.toFloat()/n)
        if(!portrait && cast<=0f)return false
        for(y in 0 until h)for(x in 0 until w){
            val face=if(!portrait)0f else interp(mask,cols,rows,(x+.5f)*cols/w-.5f,(y+.5f)*rows/h-.5f)
            if(face<=0f && cast<=0f)continue
            val i=y*w+x
            val c=pixels[i]
            var r=(c and 255).toFloat()
            var g=((c ushr 8) and 255).toFloat()
            var b=((c ushr 16) and 255).toFloat()
            val rg=r-g;val gb=g-b;val span=r-b
            if(cast>0f){
                val lum=.2126f*r+.7152f*g+.0722f*b
                val near=1-smooth(13f,46f,max(abs(rg),abs(gb)))
                val amber=smooth(-9f,17f,rg)*smooth(2f,31f,gb)*(1-smooth(.76f,.96f,gb/max(span,1f)))*
                    smooth(23f,85f,r)*(1-smooth(224f,255f,r))
                val bias=cast*(1-face)
                val lift=near*smooth(82f,192f,lum)*(1-smooth(213f,253f,lum))
                val pale=smooth(60f,167f,b)
                val mid=smooth(10f,85f,g)*(1-smooth(176f,245f,g))
                val yellow=smooth(32f,97f,gb)
                r+=bias*(17*lift+amber*(.16f*gb+12-10*pale)*mid)
                g+=bias*(11*lift+amber*(8+18*pale+5*yellow)*mid)
                b+=bias*(14*lift+amber*(.40f*gb+5+12*pale)*mid)
            }
            val f=face*smooth(4f,30f,rg)*smooth(-22f,3f,gb)*smooth(32f,95f,r)*
                (1-smooth(.69f,.92f,span/max(r,1f)))
            pixels.put(i,pack(c,r-f*.170f*rg,g+f*.045f*rg,b+f*(.064f*rg+.16f*gb)))
        }
        return true
    }
    private fun interp(a:FloatArray,cols:Int,rows:Int,x:Float,y:Float):Float {
        val u=x.coerceIn(0f,cols-1f);val v=y.coerceIn(0f,rows-1f)
        val i=u.toInt();val j=v.toInt()
        val p=j*cols+i;val q=if(i+1<cols)p+1 else p
        val d=if(j+1<rows)cols else 0
        val t=u-i;val s=v-j
        return (1f-s)*((1f-t)*a[p]+t*a[q])+s*((1f-t)*a[p+d]+t*a[q+d])
    }
    private fun lights(pre:Bitmap,scene:Bitmap,sky:ByteArray?):Boolean {
        if(w%4!=0 || h%4!=0 || min(w,h)<160)return false
        for(b in arrayOf(pre,scene))if(b.config!=Bitmap.Config.RGBA_F16 || b.width!=w ||
            b.height!=h || b.rowBytes%8!=0)return false
        val buf=LargeDirectBuffer.allocate(max(pre.byteCount,scene.byteCount).toLong(),"27081 linear input") ?: return false
        try {
            scene.copyPixelsToBuffer(buf)
            buf.clear()
            val src=buf.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
            val weight=Grid().weights(src,scene.rowBytes/8,sky) ?: return false
            pre.copyPixelsToBuffer(buf)
            val stride=pre.rowBytes/8
            val linear=FloatArray(65536){bits->
                val e=(bits ushr 10) and 31
                if(bits>=32768 || e==31)0f else if(e==0)bits/16777216f
                else Float.fromBits(((e+112) shl 23) or ((bits and 1023) shl 13))
            }
            for(y in 0 until h)for(x in 0 until w){
                val i=y*w+x
                val c=pixels[i]
                val r=(c and 255).toFloat()
                val g=((c ushr 8) and 255).toFloat()
                val b=((c ushr 16) and 255).toFloat()
                val lum=.2126f*r+.7152f*g+.0722f*b
                if(lum<=224f)continue
                val k=4*(y*stride+x)
                val low=minOf(linear[src[k].toInt() and 65535],linear[src[k+1].toInt() and 65535],
                    linear[src[k+2].toInt() and 65535])
                if(low<=.925f)continue
                val a=interp(weight,w/4,h/4,x*.25f-.375f,y*.25f-.375f)*smooth(.925f,.997f,low)*
                    smooth(224f,245f,lum)*(1-smooth(38f,75f,maxOf(r,g,b)-minOf(r,g,b)))
                if(a>0f)pixels.put(i,pack(c,r+(255-r)*a,g+(255-g)*a,b+(255-b)*a))
            }
            return true
        } finally {LargeDirectBuffer.free(buf)}
    }
    private inner class Grid {
    private val nx=w/4
    private val ny=h/4
    private val n=nx*ny
    private fun reflect(i:Int,n:Int)=if(i<0)-i else if(i>=n)2*n-2-i else i
    private fun distance(active:BooleanArray):FloatArray {
        val d=FloatArray(n){if(active[it])0f else 1e6f}
        val dx=intArrayOf(-1,0,-1,1,-2,2,-1,1)
        val dy=intArrayOf(0,-1,-1,-1,-1,-1,-2,-2)
        for(dir in intArrayOf(1,-1))for(k in 0 until n){
            val i=if(dir==1)k else n-1-k
            if(d[i]==0f)continue
            val x=i%nx;val y=i/nx
            var v=d[i]
            for(j in dx.indices){
                val u=x+dir*dx[j];val r=y+dir*dy[j]
                if(u in 0 until nx && r in 0 until ny)
                    v=min(v,d[r*nx+u]+if(j<2)1f else if(j<4)1.4f else 2.1969f)
            }
            d[i]=v
        }
        return d
    }
    private fun blur(a:FloatArray,sigma:Double):FloatArray {
        val r=round(4*sigma).toInt()
        val k=FloatArray(2*r+1){exp(-.5*((it-r)/sigma).pow(2)).toFloat()}
        val total=k.sum()
        for(i in k.indices)k[i]/=total
        val tmp=FloatArray(n)
        for(y in 0 until ny)for(x in 0 until nx){
            var s=0f
            for(j in -r..r)s+=k[j+r]*a[y*nx+reflect(x+j,nx)]
            tmp[y*nx+x]=s
        }
        for(y in 0 until ny)for(x in 0 until nx){
            var s=0f
            for(j in -r..r)s+=k[j+r]*tmp[reflect(y+j,ny)*nx+x]
            a[y*nx+x]=s
        }
        return a
    }
    // Elliptical dilation via sliding maxima on nonempty rows.
    private fun reach(a:FloatArray):FloatArray {
        val out=FloatArray(n)
        val queue=IntArray(nx)
        for(y in 0 until ny){
            val row=y*nx
            if((0 until nx).none{a[row+it]>0f})continue
            for(dy in -40..40){
                val radius=round(sqrt(1600.0-dy*dy)).toInt()
                val dst=(y+dy)*nx
                if(dst !in out.indices)continue
                var head=0;var tail=0;var j=0
                for(x in 0 until nx){
                    while(head<tail && queue[head]<x-radius)head++
                    while(j<nx && j<=x+radius){
                        while(head<tail && a[row+queue[tail-1]]<=a[row+j])tail--
                        queue[tail++]=j++
                    }
                    out[dst+x]=max(out[dst+x],a[row+queue[head]])
                }
            }
        }
        return blur(out,4.0)
    }
    fun weights(src:ShortBuffer,stride:Int,sky:ByteArray?):FloatArray? {
        val core=BooleanArray(n)
        val covered=BooleanArray(n)
        val rec=FloatArray(n)
        for(i in 0 until n){
            var hits=0;var mask=0;var recovered=0
            for(dy in 0..3)for(dx in 0..3){
                val y=4*(i/nx)+dy;val x=4*(i%nx)+dx
                val p=y*w+x
                val tag=src[4*(y*stride+x)+3].toInt() and 65535
                recovered+=(tag ushr 6) and 63
                if(sky!=null)mask+=sky[p].toInt() and 255
                if((tag and 63)>47 && (tag ushr 12) in 2..4){
                    val c=pixels[p]
                    if((c and 255)>242 && ((c ushr 8) and 255)>242 && ((c ushr 16) and 255)>242)hits++
                }
            }
            core[i]=hits>=8
            covered[i]=mask>328
            rec[i]=recovered/(16f*63)
        }
        if(core.none{it})return null
        val away=distance(covered)
        val support=distance(BooleanArray(n){!core[it]})
        for(i in 0 until n)support[i]=smooth(3f,6f,support[i])*smooth(4f,14f,away[i])
        if(support.none{it>0f})return null
        val area=reach(support)
        val dist=distance(core)
        val prior=blur(FloatArray(n){1-smooth(1f,18f,dist[it])},1.6)
        blur(rec,2.5)
        for(i in 0 until n){
            val protect=smooth(.25f,.90f,rec[i])*smooth(3f,12f,dist[i])
            prior[i]*=area[i]*smooth(1f,9f,away[i])*(1-protect)
        }
        return prior
    }
    }

    // Stage separately so any memory or input failure leaves the complete V5 bitmap intact.
    fun repair27080(mask:ByteArray,scene:Bitmap){
        val allow=portraitWeights ?: return
        if(w%4!=0 || h%4!=0 || scene.width!=w || scene.height!=h ||
            scene.config!=Bitmap.Config.RGBA_F16 || scene.rowBytes%8!=0)return
        try {
            val bytes=LargeDirectBuffer.allocate(scene.byteCount.toLong(),"27080 linear sky input") ?: return
            try {
                scene.copyPixelsToBuffer(bytes)
                bytes.position(0)
                val stage=LargeDirectBuffer.allocate(w.toLong()*h*4L,"27080 staged sky output") ?: return
                try {
                    val dst=stage.order(ByteOrder.LITTLE_ENDIAN).asIntBuffer()
                    dst.put(pixels.duplicate())
                    dst.position(0)
                    val corrected=DiffuseSky27080(w,h,scene.rowBytes/8,
                        bytes.order(ByteOrder.LITTLE_ENDIAN).asShortBuffer(),dst,mask,allow,tw,th).apply()
                    if(corrected)pixels.duplicate().put(dst)
                    PLog.i("Iris27079Sky","27080 diffuse sky repair applied=$corrected")
                } finally {LargeDirectBuffer.free(stage)}
            } finally {LargeDirectBuffer.free(bytes)}
        } catch(e:Exception){PLog.w("Iris27079Sky","27080 preserved V5: $e")}
          catch(e:OutOfMemoryError){PLog.w("Iris27079Sky","27080 preserved V5, memory unavailable")}
    }
}


/** Stateless Photo repair, after V5, before the SDR witness and the HDR gain fit.
 * Work on a 1/4 grid for radiometry and topology. Final colour is evaluated from
 * the original linear RGB for each pixel, never from interpolated neighbours.
 */
internal class DiffuseSky27080(
    private val w:Int, private val h:Int, private val stride:Int,
    private val src:ShortBuffer, private val base:IntBuffer, private val mask:ByteArray,
    private val allow:FloatArray, private val aw:Int, private val ah:Int
) {
    private val nx=w/4
    private val ny=h/4
    private val n=nx*ny
    private fun smooth(a:Float,b:Float,x:Float):Float {
        val t=((x-a)/(b-a)).coerceIn(0f,1f)
        return t*t*(3-2*t)
    }
    private val lut=FloatArray(65536){ bits ->
        val e=(bits ushr 10) and 31
        val m=bits and 1023
        val v=when(e){
            0 -> m/16777216f
            31 -> Float.NaN
            else -> Float.fromBits(((e+112) shl 23) or (m shl 13))
        }
        if(bits>=32768) -v else v
    }
    private fun f(i:Int)=lut[src[i].toInt() and 65535]
    private fun luma(i:Int)=max(0f,.2126f*f(i)+.7152f*f(i+1)+.0722f*f(i+2))
    private fun reflect(i:Int,n:Int)=if(i<0)-i else if(i>=n)2*n-2-i else i
    private fun box(a:FloatArray):FloatArray {
        val t=FloatArray(n)
        for(y in 0 until ny){
            var sum=0f
            for(x in -24..24)sum+=a[y*nx+abs(x)]
            for(x in 0 until nx){
                t[y*nx+x]=sum
                sum+=a[y*nx+reflect(x+25,nx)]-a[y*nx+reflect(x-24,nx)]
            }
        }
        val out=FloatArray(n)
        for(x in 0 until nx){
            var sum=0f
            for(y in -24..24)sum+=t[abs(y)*nx+x]
            for(y in 0 until ny){
                out[y*nx+x]=sum/2401f
                sum+=t[reflect(y+25,ny)*nx+x]-t[reflect(y-24,ny)*nx+x]
            }
        }
        return out
    }
    private fun gaussian(a:FloatArray):FloatArray {
        if(a.none{it>2.5f})return a
        val kernel=FloatArray(49){ exp(-(it-24)*(it-24)/72f) }
        val sum=kernel.sum()
        val tmp=FloatArray(n)
        for(y in 0 until ny)for(x in 0 until nx){
            var s=0f
            for(k in -24..24)s+=kernel[k+24]*a[y*nx+reflect(x+k,nx)]
            tmp[y*nx+x]=s/sum
        }
        for(y in 0 until ny)for(x in 0 until nx){
            var s=0f
            for(k in -24..24)s+=kernel[k+24]*tmp[reflect(y+k,ny)*nx+x]
            a[y*nx+x]=s/sum
        }
        return a
    }
    // Chamfer L2, 5x5 mask. Outside the grid has infinite distance.
    private fun distance(active:BooleanArray):FloatArray {
        val d=FloatArray(n){if(active[it])0f else 1e6f}
        val dx=intArrayOf(-1,0,-1,1,-2,2,-1,1)
        val dy=intArrayOf(0,-1,-1,-1,-1,-1,-2,-2)
        for(dir in intArrayOf(1,-1))for(k in 0 until n){
            val i=if(dir==1)k else n-1-k
            if(d[i]==0f)continue
            val x=i%nx;val y=i/nx
            var v=d[i]
            for(j in dx.indices){
                val u=x+dir*dx[j];val r=y+dir*dy[j]
                if(u in 0 until nx && r in 0 until ny)
                    v=min(v,d[r*nx+u]+if(j<2)1f else if(j<4)1.4f else 2.1969f)
            }
            d[i]=v
        }
        return d
    }
    private fun morph(a:BooleanArray,dilate:Boolean):BooleanArray {
        val out=BooleanArray(n)
        val radius=intArrayOf(5,5,5,4,3,0)
        for(i in a.indices){
            val x=i%nx;val y=i/nx
            var value=!dilate
            scan@for(dy in -5..5){
                if(y+dy !in 0 until ny)continue
                val r=radius[abs(dy)]
                for(u in max(0,x-r)..min(nx-1,x+r))
                    if(a[(y+dy)*nx+u]==dilate){value=dilate;break@scan}
            }
            out[i]=value
        }
        return out
    }
    private fun dilate(a:FloatArray):FloatArray {
        val temp=FloatArray(n)
        val output=FloatArray(n)
        for(i in a.indices){
            val x=i%nx
            var v=0f
            for(j in max(i-x,i-21)..min(i-x+nx-1,i+21))v=max(v,a[j])
            temp[i]=v
        }
        for(i in a.indices){
            var v=0f
            for(j in max(i%nx,i-21*nx)..min(n-1,i+21*nx) step nx)v=max(v,temp[j])
            output[i]=v
        }
        return output
    }
    private fun sample(a:FloatArray,cols:Int,rows:Int,x:Float,y:Float):Float {
        val u=x.coerceIn(0f,cols-1f);val v=y.coerceIn(0f,rows-1f)
        val i=u.toInt();val j=v.toInt()
        val p=j*cols+i;val q=if(i+1<cols)p+1 else p
        val d=if(j+1<rows)cols else 0
        val t=u-i;val s=v-j
        return (1f-s)*((1f-t)*a[p]+t*a[q])+s*((1f-t)*a[p+d]+t*a[q+d])
    }
    private fun quantile(a:FloatArray,count:Int,p:Double):Float {
        val x=(count-1)*p;val i=x.toInt()
        return (a[i]+(a[min(count-1,i+1)]-a[i])*(x-i)).toFloat()
    }
    private fun coverage(light:FloatArray,chrom:FloatArray,seed:FloatArray,lum:FloatArray,
                         small:FloatArray,threshold:Float,cloud:BooleanArray):FloatArray? {
        val region=morph(morph(BooleanArray(n){small[it]>threshold},true),false)
        val bad=BooleanArray(n)
        val offsets=intArrayOf(-1,1,-3,3,-nx,nx,-3*nx,3*nx)
        for(y in 3 until ny-3)for(x in 3 until nx-3){
            val i=y*nx+x
            if(!region[i] || lum[i]<=.15f || light[i]<=85f)continue
            for(k in offsets){
                val j=i+k
                if(lum[j]>1.3f*lum[i] && lum[j]>.5f && lum[j]<2.5f &&
                    light[j]-light[i]<.3f*light[j]*(1f-lum[i]/lum[j])){bad[i]=true;break}
            }
        }
        val core=FloatArray(n)
        val queue=IntArray(n)
        for(i in region.indices){
            if(!region[i])continue
            var count=0;var faults=0;var end=1;var start=0
            queue[0]=i;region[i]=false
            while(start<end){
                val j=queue[start++]
                if(cloud[j])count++
                if(bad[j])faults++
                val x=j%nx;val y=j/nx
                for(v in max(0,y-1)..min(ny-1,y+1))for(u in max(0,x-1)..min(nx-1,x+1)){
                    val k=v*nx+u
                    if(region[k]){region[k]=false;queue[end++]=k}
                }
            }
            if(count<64)continue
            val c=smooth(.001f,.01f,faults.toFloat()/count)*smooth(32f,128f,faults.toFloat())
            for(k in 0 until end)core[queue[k]]=c
        }
        if(core.none{it>0})return null
        val dist=distance(BooleanArray(n){core[it]>0})
        val blue=distance(BooleanArray(n){seed[it]>0 && chrom[it]>.65f})
        val detail=box(FloatArray(n){if(bad[it] && chrom[it]<.55f && core[it]>0)1f else 0f})
        val near=distance(BooleanArray(n){cloud[it] || (detail[it]>.012f && core[it]>0)})
        val bright=gaussian(FloatArray(n){min(small[it],6f)})
        val cover=dilate(core)
        for(i in cover.indices){
            cover[i]*=(1-smooth(2f,21f,dist[i]))*smooth(-16f,24f,blue[i]-near[i])*
                (1-smooth(.1f,.25f,near[i]/min(nx,ny)))*(1-smooth(2.5f,5f,bright[i]))
        }
        return cover
    }
    private fun fourth(a:Float):Float {val b=a*a;return b*b}
    private fun mix(old:Int,shift:Int,amount:Float,linear:Float):Int {
        val code=255f*(1.055f*max(linear,0f).pow(1f/2.4f)-.055f).coerceIn(0f,1f)
        val b=(old ushr shift) and 255
        return round(b+amount*(code-b)).toInt().coerceIn(0,255) shl shift
    }
    fun apply():Boolean {
        if(nx<26 || ny<26 || w%4!=0 || h%4!=0)return false
        require(stride>=w && src.limit()>=stride*h*4 && base.limit()>=w*h &&
            mask.size==w*h && aw>0 && ah>0 && allow.size==aw*ah)
        val lum=FloatArray(n);val chrom=FloatArray(n);val light=FloatArray(n)
        val seed=FloatArray(n);val values=FloatArray(n)
        var count=0
        for(i in 0 until n){
            val x=4*(i%nx);val y=4*(i/nx);val p=y*w+x
            var sum=0
            for(dy in 0..3)for(dx in 0..3)sum+=mask[p+dy*w+dx].toInt() and 255
            val j=4*(y*stride+x)
            val r=f(j);val g=f(j+1);val b=f(j+2)
            lum[i]=luma(j)
            if(!lum[i].isFinite())return false
            chrom[i]=max(r,max(g,b))-min(r,min(g,b))
            val c=base[p]
            light[i]=.2126f*(c and 255)+.7152f*((c ushr 8) and 255)+.0722f*((c ushr 16) and 255)
            if(sum>=224*16-8){seed[i]=1f;values[count++]=lum[i]}
        }
        if(count<64)return false
        java.util.Arrays.sort(values,0,count)
        val med=quantile(values,count,.5)
        if(med<=0f || !med.isFinite())return false
        val diffuse=FloatArray(n)
        for(i in lum.indices){
            chrom[i]/=max(lum[i],med*1e-6f)
            lum[i]/=med
            if(seed[i]>0 && lum[i]>.25f && lum[i]<2.5f && chrom[i]<.5f)diffuse[i]=1f
        }
        val area=box(seed);val dc=box(diffuse)
        val cloud=BooleanArray(n){diffuse[it]>0 && dc[it]/max(area[it],.05f)>.65f}
        if(cloud.count{it}<64)return false

        // Log-spaced radiance histogram (13 mantissa bits) bounds heap use for large skies.
        val hist=IntArray(1 shl 21)
        var total=0
        for(p in mask.indices)if((mask[p].toInt() and 255)>=224){
            val v=luma(4*((p/w)*stride+p%w))/med
            if(!v.isFinite())return false
            hist[v.toRawBits() ushr 10]++
            total++
        }
        if(total<64)return false
        fun rank(k:Int):Float {
            var left=k
            for(j in hist.indices){
                if(left<hist[j])return Float.fromBits(j shl 10)
                left-=hist[j]
            }
            return 0f
        }
        fun percentile(p:Double):Float {
            val t=p*(total-1);val k=t.toInt()
            val a=rank(k);return a+(rank(k+1)-a)*(t-k).toFloat()
        }
        val lo=percentile(.15);val peak=percentile(.985)
        if(peak<=0f || !peak.isFinite())return false
        val small=FloatArray(n)
        // Exact centre four taps of bilinear 4:1 reduction after 5x5 maximum.
        for(i in small.indices){
            val x=4*(i%nx);val y=4*(i/nx)
            var a=0f;var b=0f;var c=0f;var d=0f
            for(r in -1..4)for(u in -1..4){
                val v=luma(4*((y+r).coerceIn(0,h-1)*stride+(x+u).coerceIn(0,w-1)))
                if(!v.isFinite())return false
                if(r<4){if(u<4)a=max(a,v);if(u>=0)b=max(b,v)}
                if(r>=0){if(u<4)c=max(c,v);if(u>=0)d=max(d,v)}
            }
            small[i]=(a+b+c+d)*.25f/med
        }
        val region=coverage(light,chrom,seed,lum,small,min(lo*.68f,peak*.37f),cloud) ?: return false
        // All validation and allocation precedes the first write. The caller commits
        // only the completed output. Preserve the bitmap alpha and all non-scene tags.
        for(y in 0 until h)for(x in 0 until w){
            val j=4*(y*stride+x)
            if((src[j+3].toInt() ushr 12) !in 2..4)continue
            val weight=sample(region,nx,ny,x*.25f-.375f,y*.25f-.375f)
            if(weight<=0f)continue
            val protection=round(255f*sample(allow,aw,ah,(x+.5f)*aw/w-.5f,(y+.5f)*ah/h-.5f))/255f
            val v=luma(j)/med;val z=v/peak
            val amount=weight*protection*smooth(0f,.083f,z)
            if(amount<=0f)continue
            val code=min(4f,1.02f*sqrt(z)*(.88f+.12f*min(1f,z)))
            val target=code/(1f+fourth(fourth(code))).pow(.0625f)
            val level=((target+.055f)/1.055f).pow(2.4f)
            val den=max(v,1e-5f)
            val red=(f(j)/med/den-1f)*1.16f
            val green=(f(j+1)/med/den-1f)*1.16f
            val blue=(f(j+2)/med/den-1f)*1.16f
            val hi=max(0f,max(red,max(green,blue)))*level/max(1f-level,1e-5f)
            val low=max(0f,-min(red,min(green,blue)))
            val roll=(1f+fourth(hi)+fourth(low)).pow(-.25f)
            val p=y*w+x;val old=base[p]
            base.put(p,(old and -16777216) or mix(old,0,amount,level*(1+red*roll)) or
                mix(old,8,amount,level*(1+green*roll)) or mix(old,16,amount,level*(1+blue*roll)))
        }
        return true
    }
}
