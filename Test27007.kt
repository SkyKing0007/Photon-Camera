package com.hinnka.mycamera.processor.experimentc.original129.raw
import com.hinnka.mycamera.processor.experimentc.original129.processor.*
import kotlin.math.abs
private fun near(a: Float,b: Float) = check(abs(a-b)<0.00001f) { "$a != $b" }
fun main() {
    val base=PhotonSharpenTuning.PHOTO_27007
    val snrs=listOf(0f,5f,7.5f,10f,15f,20f,30f,40f,60f,80f,100f)
    val sliders=(0..100).map { RawSharpeningDefaults.toMgcCurveStrength27007(it/100f) }
    check(sliders.zipWithNext().all { it.first < it.second }); near(sliders[20],.5f); near(sliders[40],1f); near(sliders[100],2f)
    val expected=listOf(.02f,.01f,.01f,.008f,.008f)
    check(base.nodes.map { it.band0.lowContrastInput }==expected)
    check(base.nodes.map { it.band1.lowContrastGain }==listOf(1f,1.2f,1.4f,1.15f,1.15f))
    var count=0
    for(snr in snrs) {
        val unity=MgcSharpenCurveBuilder.build(snr,base,1f)
        for (b in listOf(PhotonSharpenBands(), PhotonSharpenBands(0f, .5f, 2f))) {
            val legacy=PhotonSharpenTuning.DEFAULT.copy(amount=b,contrast27003=PhotonSharpenContrast27003(.5f,.3f,.7f))
            check(MgcSharpenCurveBuilder.build(snr,legacy,1f).points.contentEquals(MgcSharpenCurveBuilder27006.build(snr,legacy).points))
        }
        for(chosenBand in 0..2) for(master in listOf(0f,.1f,.5f,1f,1.5f,2f)) for(band in listOf(0f,.1f,1f,2f)) for(low in listOf(0f,.5f,1f)) for(main in listOf(0f,.5f,1f)) for(high in listOf(0f,.5f,1f)) {
            val tune=base.copy(amount=PhotonSharpenBands(if(chosenBand==0)band else 1f,if(chosenBand==1)band else 1f,if(chosenBand==2)band else 1f),contrast27003=PhotonSharpenContrast27003(low,main,high))
            val actual=MgcSharpenCurveBuilder.build(snr,tune,master)
            near(actual.interpolation,unity.interpolation)
            for(b in 0..2) {
                val amount=master*tune.amount[b]
                for(k in 0..4) {
                    val i=5*b+k; val x=actual.points[i]; val y=actual.points[i+15]; near(x,unity.points[i]); check(y>=0f&&y.isFinite());
                    val expectedY=when(k) {
                        1 -> x+(unity.points[i+15]-x)*amount*low
                        2 -> x+(unity.points[i+15]-x)*amount*main
                        3,4 -> x-unity.points[5*b+3]*(1-high)*amount.coerceAtMost(1f)
                        else -> x
                    };near(y,expectedY)
                }
                near(actual.points[5*b+19]-actual.points[5*b+18],actual.points[5*b+4]-actual.points[5*b+3])
            };count++
        }
    }
    println("PASS: $count adaptive combinations; all controls, zero identity, ordered knots, tail slope, unchanged SNR, master range/anchors")
}
