package com.hinnka.mycamera.processor.experimentc.original129.processor
import kotlin.math.abs
fun main(){
 val s=Iris27020SabreAuxiliaryShaders
 fun eval(quality:Double,inliers:Int,short:Boolean=false,texture:Boolean=true):Iris27020SabreAuxiliaryShaders.Admission27021 {
    val a=FloatArray(96*72*4)
    repeat(96*72){i->a[4*i]=if(i<inliers)1f else 0f;a[4*i+1]=1f;a[4*i+2]=if(texture).02f else 0f;a[4*i+3]=(.02*quality*quality).toFloat()}
    return s.assess27021(a,96,72,short,if(short)2f else .21f)
 }
 var checks=0;fun verify(ok:Boolean){check(ok){"failed ${checks+1}"};checks++}
 for(n in listOf(4126,4014,3951)){
   val a=eval(1.0,n);verify(a.accepted && a.sharpnessRamp==1f)
   verify(!eval(1.0,n,true).accepted)
   verify(!eval(.2,n).accepted)
 }
 verify(!eval(1.0,2316,true).accepted);verify(eval(1.0,5000,true).accepted)
 verify(eval(.8,4000).accepted && abs(eval(.8,4000).sharpnessRamp-.5f)<.0001f)
 verify(eval(.5,4000).accepted && eval(.5,4000).sharpnessRamp==0f)
 verify(!eval(1.0,40).accepted);verify(!eval(1.0,4000,texture=false).accepted)
 verify(!eval(Double.NaN,4000).accepted)
 // Untextured regions cannot veto valid structural evidence, but mismatched structure and hard motion still count.
 val fixture=FloatArray(96*72*4)
 repeat(96*72){i->fixture[4*i]=if(i<2000)1f else 0f;fixture[4*i+1]=1f;fixture[4*i+2]=if(i<2200).02f else 0f;fixture[4*i+3]=1f}
 val trial=s.assess27021(fixture,96,72,true,2f)
 verify(trial.accepted && trial.shortStructuralObserved==2200 && trial.shortStructuralInliers==2000)
 repeat(1500){i->fixture[4*(2200+i)+3]=2f}
 val veto=s.assess27021(fixture,96,72,true,2f)
 verify(!veto.accepted && veto.shortMotionVeto==1500)
 verify(!s.assess27021(fixture,96,72,true,1f).accepted)
 // Local SHORT policy may admit a frame for per-pixel validation; does not force fusion.
 verify(s.assess27021(fixture,96,72,true,2f,localShort27023=true).accepted)
 verify(!s.assess27021(fixture,96,72,true,1f,localShort27023=true).accepted)
 verify(!s.assess27021(FloatArray(fixture.size),96,72,true,2f,localShort27023=true).accepted)
 println("PASS $checks real Kotlin role-specific admission assertions; historic counts are hypothetical sharpness fixtures, not device replay")
}
