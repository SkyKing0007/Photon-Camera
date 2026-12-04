package com.hinnka.mycamera.processor.experimentc.original129.processor
import java.io.File
fun main(args:Array<String>){val d=File(args[0]);d.mkdirs(); val s=Iris27020SabreAuxiliaryShaders; listOf("gather" to s.gather,"combine" to s.combine,"encodeRange" to s.encodeRange,"normal" to GlesMgcRawSabreShaders.merge,"alignmentEvidence" to s.alignmentEvidence,"dualScene" to s.dualScene,"finishHdr" to s.finishHdr,"evidenceProbe" to s.evidenceProbe,"corroborate" to s.corroborate,"finalEvidence27021" to s.finalEvidence27021).forEach{(n,v)->File(d,"$n.frag").writeText(v)}}
