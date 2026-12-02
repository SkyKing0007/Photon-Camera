package com.hinnka.mycamera.processor.experimentc.original129.raw
import com.hinnka.mycamera.processor.experimentc.original129.processor.*
import java.io.File
fun main(args: Array<String>) {
    val sliders=(0..100).map { RawSharpeningDefaults.toMgcCurveStrength27007(it/100f) }
    check(sliders.zipWithNext().all { it.first < it.second })
    check(sliders[20]==.5f && sliders[40]==1f && sliders[100]==2f)
    val p=PhotonSharpenTuning.PHOTO_27007
    val d=MgcSharpenCurveBuilder.build(16f,p).points
    check(d.size==84 && d[3*7]==.0281875f && d[3*11+1]==-.006488281f)
    check(MgcSharpenCurveBuilder.build(4f,p).points[3*13]==.017101558f)
    check(MgcSharpenCurveBuilder.build(8f,p).points[3*13]==.018648433f)
    check(MgcSharpenCurveBuilder.build(12f,p).points[3*13]==(.018648433f+.07433594f)*.5f)
    for(snr in listOf(0f,4f,6f,8f,12f,16f,32f,48f,64f,100f)) {
        val legacy=MgcSharpenCurveBuilder.build(snr,p.copy(adaptiveMaster27007=false)).points
        val new=MgcSharpenCurveBuilder.build(snr,p).points
        check(new.copyOfRange(54,84).contentEquals(legacy))
        val zero=MgcSharpenCurveBuilder.build(snr,p,0f).points
        check(zero.take(54).all { it==0f })
        for(low in listOf(0f,1f)) for(main in listOf(0f,1f)) for(high in listOf(0f,1f)) {
            val tuning=p.copy(amount=PhotonSharpenBands(2f,2f,2f), contrast27003=PhotonSharpenContrast27003(low,main,high))
            val v=MgcSharpenCurveBuilder.build(snr,tuning,2f).points
            for(i in 0..17) for(b in 0..2) check(v[3*i+b].isFinite() && MgcSharpenCurveBuilder.contrastKnots27015[i]+v[3*i+b]>=0f)
        }
    }
    check(MgcSharpenCurveBuilder.build(16f,PhotonSharpenTuning.DEFAULT).points.size==30)
    val disabled=MgcSharpenCurveBuilder.build(16f,p.copy(amount=PhotonSharpenBands(0f,0f,0f))).points
    check(disabled.take(54).all { it==0f })
    check((0..4).all { disabled[54+10+it]==disabled[54+25+it] })
    var count=0
    for(snr in listOf(0f,5f,7.5f,10f,15f,20f,30f,40f,60f,80f,100f)) {
      val unity=MgcSharpenCurveBuilder.build(snr,p,1f)
      for(chosenBand in 0..2) for(master in listOf(0f,.1f,.5f,1f,1.5f,2f)) for(band in listOf(0f,.1f,1f,2f)) for(low in listOf(0f,.5f,1f)) for(main in listOf(0f,.5f,1f)) for(high in listOf(0f,.5f,1f)) {
        val tune=p.copy(amount=PhotonSharpenBands(if(chosenBand==0)band else 1f,if(chosenBand==1)band else 1f,if(chosenBand==2)band else 1f),contrast27003=PhotonSharpenContrast27003(low,main,high))
        val actual=MgcSharpenCurveBuilder.build(snr,tune,master)
        val legacy=MgcSharpenCurveBuilder.build(snr,tune.copy(adaptiveMaster27007=false),master)
        check(actual.interpolation==unity.interpolation && actual.points.copyOfRange(54,84).contentEquals(legacy.points))
        for(i in 0..17) for(b in 0..1) {
          val x=MgcSharpenCurveBuilder.contrastKnots27015[i];val amount=master*tune.amount[b]
          val w=((x-.008f)/(.02f-.008f)).coerceIn(0f,1f);val h=((x-.02f)/(.03f-.02f)).coerceIn(0f,1f)
          val expect=(unity.points[3*i+b]*amount*(low*(1f-w)+main*w)-(1f-high)*minOf(x,.03f)*h*amount.coerceAtMost(1f)).coerceAtLeast(-x)
          check(kotlin.math.abs(actual.points[3*i+b]-expect)<1e-6f)
          if(amount==0f) check(actual.points[3*i+b]==0f)
        }
        count++
      }
    }
    println("PASS $count live adaptive combinations; SNR, all controls, identity and exact legacy third band")
    val out=File(args[0]);out.mkdirs()
    File(out,"output.frag").writeText(GlesMgcSharpenShaders.outputShader)
    File(out,"luma.frag").writeText(GlesMgcSharpenShaders.lumaShader)
    File(out,"level1.frag").writeText(GlesMgcSharpenShaders.level1Shader)
    File(out,"level2.frag").writeText(GlesMgcSharpenShaders.level2Shader)
    File(out,"guided_output.frag").writeText(GlesMgcGuidedUpsampleShaders.outputShader)
    File(out,"kernel.glsl").writeText(GlesMgcSharpenShaders.kernel)
    File(out,"curves.txt").writeText(d.joinToString(" "))
    println("PASS actual host Kotlin compiler: donor SNR/contrast knots, signed deltas, bounded sliders, legacy Night ABI and preserved third band")
}
