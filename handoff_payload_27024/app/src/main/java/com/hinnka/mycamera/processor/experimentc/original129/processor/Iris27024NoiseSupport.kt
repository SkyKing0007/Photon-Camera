package com.hinnka.mycamera.processor.experimentc.original129.processor

/** Representative propagated variance: sampled exact RBF weights, not planned burst count.
 * Per-frame tap weights are grouped conservatively. The two groups are independent RAW exposures.
 * Upper quartile across the full field and observed shadow subset avoids advertising ideal support
 * in motion-rejected or dark regions. This is a global fit, not a per-pixel covariance model. */
internal object Iris27024NoiseSupport {
    data class Summary(val model: MgcSabreMergedNoiseModel.Output, val effectiveGreenFrames: Float, val shadowSamples: Int)
    fun conservative(frames: List<MgcSabreMergedNoiseModel.Frame>, seed: Float): MgcSabreMergedNoiseModel.Output {
        require(frames.isNotEmpty())
        return MgcSabreMergedNoiseModel.Output(FloatArray(3){c->frames.maxOf{it.read[c]}},FloatArray(3){c->frames.maxOf{it.shot[c]}},FloatArray(128){seed})
    }
    fun summarize(read:FloatArray,shot:FloatArray,seed:Float):Summary? {
        if(read.size!=shot.size||read.size%4!=0||read.isEmpty())return null
        val valid=(read.indices step 4).filter{i->read[i+3].isFinite()&&read[i+3]>=0f&&shot[i+3].isFinite()&&shot[i+3]>=.999f&&(0..2).all{c->read[i+c].isFinite()&&read[i+c]>=0f&&shot[i+c].isFinite()&&shot[i+c]>=0f&&read[i+c]+shot[i+c]>0f}}
        if(valid.size<maxOf(1,read.size/8))return null
        val shadows=valid.filter{read[it+3]<.0625f}
        fun q(values:List<Float>,fraction:Double):Float { val sorted=values.sorted();return sorted[((sorted.size-1)*fraction).toInt()] }
        fun coefficient(v:FloatArray,c:Int):Float {
            val full=q(valid.map{v[it+c]},.75)
            return if(shadows.size>=24)maxOf(full,q(shadows.map{v[it+c]},.75))else full
        }
        return Summary(MgcSabreMergedNoiseModel.Output(FloatArray(3){coefficient(read,it)},FloatArray(3){coefficient(shot,it)},FloatArray(128){seed}),q(valid.map{shot[it+3]},.25),shadows.size)
    }
}
