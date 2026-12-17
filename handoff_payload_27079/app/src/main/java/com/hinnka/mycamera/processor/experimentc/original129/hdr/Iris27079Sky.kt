package com.hinnka.mycamera.processor.experimentc.original129.hdr

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import org.tensorflow.lite.Interpreter
import java.nio.*
import kotlin.math.*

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
    private fun faces():List<Face>{
        val rgb=sample(tw,th)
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
                if(score<.6f)continue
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
    fun mask():ByteArray?{
        if(w<64 || h<64 || w%2!=0 || h%2!=0)return null
        val sky=consensus() ?: return null
        val allow=protection()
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
}
