package com.hinnka.mycamera.processor.experimentc.original129.processor

import kotlin.math.*

/** Capture-private SHORT registration. Geometry is fitted once per frame from distributed,
 * mutually matched, common-exposure green observations. No tile owns highlight admission.
 * Coordinates below are physical RAW pixel centers, not Bayer-quad or normalized units. */
internal object Iris27044ShortGlobalAlignment {
    internal data class Model(val a:Double,val b:Double,val tx:Double,val ty:Double,
        val count:Int=0,val trainFraction:Double=0.0,val holdoutFraction:Double=0.0,val maxShift:Double=0.0) {
        fun dx(x:Double,y:Double)=(a-1.0)*x-b*y+tx
        fun dy(x:Double,y:Double)=b*x+(a-1.0)*y+ty
    }
    private data class Match(val x:Double,val y:Double,val dx:Double,val dy:Double)
    private data class Delta(val x:Double,val y:Double)
    private const val BORDER=11
    private const val R=4
    private const val SEARCH=5
    private const val CELL=24
    private const val MAX_SHIFT=14.95
    private fun integral(w:Int,h:Int,values:DoubleArray):DoubleArray {
        val stride=w+1;val out=DoubleArray(stride*(h+1))
        for(y in 0 until h){var sum=0.0;for(x in 0 until w){sum+=values[y*w+x];out[(y+1)*stride+x+1]=out[y*stride+x+1]+sum}}
        return out
    }
    private fun rect(a:DoubleArray,stride:Int,x:Int,y:Int,r:Int):Double {
        val l=x-r;val t=y-r;val rr=x+r+1;val bb=y+r+1
        return a[bb*stride+rr]-a[t*stride+rr]-a[bb*stride+l]+a[t*stride+l]
    }
    private fun match(a:FloatArray,b:FloatArray,w:Int,h:Int,x:Int,y:Int):Delta? {
        if(x<BORDER||y<BORDER||x>=w-BORDER||y>=h-BORDER)return null
        val n=(R*2+1)*(R*2+1);val patch=DoubleArray(n);var total=0.0;var k=0
        for(j in -R..R)for(i in -R..R){val v=a[(y+j)*w+x+i].toDouble();patch[k++]=v;total+=v}
        val mean=total/n;var norm=0.0
        for(i in patch.indices){patch[i]-=mean;norm+=patch[i]*patch[i]}
        if(norm<1e-7)return null
        val side=SEARCH*2+1;val scores=DoubleArray(side*side){-1.0};var best=-1.0;var bx=0;var by=0
        for(dy in -SEARCH..SEARCH)for(dx in -SEARCH..SEARCH){
            var sum=0.0;var sq=0.0;var cross=0.0;k=0
            for(j in -R..R)for(i in -R..R){val v=b[(y+dy+j)*w+x+dx+i].toDouble();sum+=v;sq+=v*v;cross+=v*patch[k++]}
            val varB=sq-sum*sum/n
            val score=if(varB>1e-7)cross/sqrt(norm*varB) else -1.0
            scores[(dy+SEARCH)*side+dx+SEARCH]=score
            if(score>best){best=score;bx=dx+SEARCH;by=dy+SEARCH}
        }
        if(best<.82||bx==0||by==0||bx==side-1||by==side-1)return null
        var second=-1.0
        for(j in 0 until side)for(i in 0 until side)if(abs(i-bx)>1||abs(j-by)>1)second=max(second,scores[j*side+i])
        if(best-second<.035)return null
        fun sub(l:Double,m:Double,r:Double)=(.5*(l-r)/min(l-2*m+r,-1e-7)).coerceIn(-.5,.5)
        return Delta(bx-SEARCH+sub(scores[by*side+bx-1],best,scores[by*side+bx+1]),
            by-SEARCH+sub(scores[(by-1)*side+bx],best,scores[(by+1)*side+bx]))
    }
    private fun correspondences(a:FloatArray,b:FloatArray,w:Int,h:Int):List<Match>{
        val n=w*h;val xx=DoubleArray(n);val yy=DoubleArray(n);val xy=DoubleArray(n);val bad=DoubleArray(n)
        for(i in 0 until n)bad[i]=if(a[i]>.995f||!a[i].isFinite()||!b[i].isFinite())1.0 else 0.0
        for(y in 1 until h-1)for(x in 1 until w-1){val i=y*w+x
            val gx=(a[i+1]-a[i-1])*.5;val gy=(a[i+w]-a[i-w])*.5
            xx[i]=gx*gx;yy[i]=gy*gy;xy[i]=gx*gy
        }
        val ix=integral(w,h,xx);val iy=integral(w,h,yy);val ixy=integral(w,h,xy);val ib=integral(w,h,bad);val stride=w+1
        val out=ArrayList<Match>()
        for(y in BORDER until h-BORDER step CELL)for(x in BORDER until w-BORDER step CELL){
            var best=.0004;var px=-1;var py=-1
            for(j in y until min(y+CELL,h-BORDER))for(i in x until min(x+CELL,w-BORDER)){
                if(rect(ib,stride,i,j,R)>.5)continue
                val ax=rect(ix,stride,i,j,2);val ay=rect(iy,stride,i,j,2);val az=rect(ixy,stride,i,j,2)
                val ev=(ax+ay-sqrt((ax-ay)*(ax-ay)+4*az*az))*.5
                if(ev>best){best=ev;px=i;py=j}
            }
            if(px<0)continue
            val d=match(a,b,w,h,px,py)?:continue
            val u=(px+d.x).roundToInt();val v=(py+d.y).roundToInt()
            val reverse=match(b,a,w,h,u,v)?:continue
            if(hypot(u+reverse.x-px,v+reverse.y-py)>.75)continue
            out.add(Match(px*4.0+2.0,py*4.0+2.0,d.x*4.0,d.y*4.0))
        }
        return out
    }
    private fun error(m:Model,p:Match)=hypot(m.dx(p.x,p.y)-p.dx,m.dy(p.x,p.y)-p.dy)
    private fun fit(points:List<Match>):Model? {
        if(points.size<2)return null
        val x=points.map{it.x}.average();val y=points.map{it.y}.average()
        val u=points.map{it.dx}.average();val v=points.map{it.dy}.average()
        var den=0.0;var real=0.0;var imag=0.0
        for(p in points){val px=p.x-x;val py=p.y-y;val du=p.dx-u;val dv=p.dy-v
            den+=px*px+py*py;real+=px*du+py*dv;imag+=px*dv-py*du}
        if(den<1.0)return null
        val a=real/den;val b=imag/den
        return Model(1.0+a,b,u-a*x+b*y,v-b*x-a*y)
    }
    private fun shift(m:Model,w:Int,h:Int):Double {
        var peak=0.0
        for(y in doubleArrayOf(0.0,h.toDouble()))for(x in doubleArrayOf(0.0,w.toDouble()))peak=max(peak,hypot(m.dx(x,y),m.dy(x,y)))
        return peak
    }
    private fun constrain(m:Model,w:Int,h:Int):Model? {
        // Bound the whole field rather than using a clipped tile veto. Refit toward
        // translation around image center, then independently validate the constrained model.
        val cx=w*.5;val cy=h*.5;val dx=m.dx(cx,cy);val dy=m.dy(cx,cy)
        if(hypot(dx,dy)>MAX_SHIFT)return null
        for(i in 20 downTo 0){val s=i/20.0;val a=(m.a-1.0)*s;val b=m.b*s
            val n=Model(1.0+a,b,dx-a*cx+b*cy,dy-b*cx-a*cy)
            if(shift(n,w,h)<=MAX_SHIFT)return n
        }
        return null
    }
    fun estimate(reference:FloatArray,short:FloatArray,w:Int,h:Int,rawW:Int,rawH:Int):Model? {
        if(w<64||h<64||reference.size!=w*h||short.size!=w*h||rawW/4!=w||rawH/4!=h)return null
        val all=correspondences(reference,short,w,h)
        if(all.size<32)return null
        val train=all.filterIndexed{i,_->i%4!=0};val hold=all.filterIndexed{i,_->i%4==0}
        fun spread(p:List<Match>):Boolean = p.map{(if(it.x<rawW*.5)0 else 1)+(if(it.y<rawH*.5)0 else 2)}.toSet().size>=3
        if(!spread(train)||!spread(hold))return null
        // Deterministic robust fit; the held-out points are never used in choosing a model.
        var best:Model?=null;var bestCount=0;var bestError=Double.POSITIVE_INFINITY
        var rng=27044L
        fun next():Int {rng=(rng*1664525L+1013904223L) and 0xffffffffL;return (rng%train.size).toInt()}
        for(iter in 0 until 768){val p=train[next()];val q=train[next()]
            if(hypot(p.x-q.x,p.y-q.y)<128.0)continue
            val m=fit(listOf(p,q))?:continue
            if(abs(m.a-1.0)>.015||abs(m.b)>.015)continue
            var count=0;var sum=0.0
            for(k in train){val e=error(m,k);if(e<=2.0){count++;sum+=e*e}}
            if(count>bestCount||count==bestCount&&sum<bestError){best=m;bestCount=count;bestError=sum}
        }
        var model=best?:return null
        repeat(2){model=fit(train.filter{error(model,it)<=2.0})?:return null}
        val safe=constrain(model,rawW,rawH)?:return null
        val fitPoints=train.filter{error(safe,it)<=3.0};val held=hold.filter{error(safe,it)<=3.0}
        val ft=fitPoints.size.toDouble()/train.size;val fh=held.size.toDouble()/hold.size
        if(ft<.65||fh<.65||!spread(fitPoints)||!spread(held))return null
        return safe.copy(count=all.size,trainFraction=ft,holdoutFraction=fh,maxShift=shift(safe,rawW,rawH))
    }
    /** A 2x2 texture with bilinear filtering represents the affine flow exactly. */
    fun flowTexture(m:Model,w:Int,h:Int):FloatArray {
        val v=FloatArray(16);var i=0
        for(y in doubleArrayOf(0.0,h.toDouble()))for(x in doubleArrayOf(0.0,w.toDouble())){
            v[i++]=(m.dx(x,y)/w).toFloat();v[i++]=(m.dy(x,y)/h).toFloat();v[i++]=0f;v[i++]=0f
        }
        return v
    }
}
