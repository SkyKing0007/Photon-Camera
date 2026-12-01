package com.hinnka.mycamera.processor.experimentc.original129.raw
fun testBands(){
 for(snr in listOf(3.5f,5f,9f,18f,36f)){
  val corr=FloatArray(128){1f};val ln=MgcLumaNoiseModel.Q14LumaNoise(100f/snr,10f/snr,.02f/snr,corr);val cn=MgcChromaNoiseModel.Q14ChromaNoise(floatArrayOf(100f,120f,80f).map{it/snr}.toFloatArray(),10f/snr,.02f/snr,corr)
  for(band in 0..4){val s=FloatArray(5){if(it==band)0f else 1f};val l=MgcLumaNoiseModel.buildPyramidParams(ln,1f,0f,s,FloatArray(5){4f},FloatArray(5){.5f},userBandGain=s);val c=MgcChromaNoiseModel.buildPyramidParams(cn,1f,0f,s,FloatArray(5){4f},userBandGain=s);for(level in 0..3){check(l[level].branch0.bypass==(band==level+1));check(l[level].branch1.bypass==(band==level));check(c[level,0].bypass==(band==level+1));check(c[level,1].bypass==(band==level));}}
 }
 println("PASS 25 independent zero-band coefficient-to-branch cases per channel across 5 synthetic noise coordinates")
}
