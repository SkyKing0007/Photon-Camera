package com.hinnka.mycamera.processor.experimentc.original129.raw
import kotlin.math.abs
fun main(){
 val base=MgcChromaNoiseModel.Q14ChromaNoise(floatArrayOf(1f,2f,3f),2f,1f,FloatArray(128){.5f})
 val low=MgcChromaNoiseModel.Q14ChromaNoise(floatArrayOf(.01f,.02f,.03f),.01f,0f,FloatArray(128){1f})
 val q=MgcChromaNoiseModel.withObservedFloor27024(base,low)
 check(q.read.contentEquals(floatArrayOf(.25f,.5f,.75f)))
 check(q.sharedShot==.5f && q.sharedQuadratic==.25f)
 check(q.correlation.all{it==1f})
 val p1=MgcChromaNoiseModel.buildPyramidParams(base,0f,1f,FloatArray(5){1f},FloatArray(5){0f})
 val p2=MgcChromaNoiseModel.buildPyramidParams(q,0f,1f,FloatArray(5){1f},FloatArray(5){0f})
 for(i in 0..3)for(j in 0..1)check(p1[i,j]==p2[i,j]) {"two-axis variance normalization changed base at $i/$j"}
 val high=low.copy(read=floatArrayOf(5f,7f,9f),sharedShot=4f,correlation=FloatArray(128){if(it in 56..71) 3f else 5f/7f})
 val q2=MgcChromaNoiseModel.withObservedFloor27024(base,high)
 check(q2.read.indices.all{abs(q2.read[it]-high.read[it])<1e-5})
 check(q2.correlation[64]>q2.correlation[0]);check(abs(q2.correlation.average()-1)<1e-6)
 check(MgcChromaNoiseModel.withObservedFloor27024(base,null)===base)
 val disabled=MgcChromaNoiseModel.buildPyramidParams(q2,0f,1f,FloatArray(5){1f},FloatArray(5){0f},FloatArray(5))
 check((0..3).all{i->(0..1).all{j->disabled[i,j].bypass}})
 println("PASS chroma observed variance floor, spectrum units, 8 exact legacy branch matches, low-frequency shape and zero user gain bypass")
}
