package com.hinnka.mycamera.processor.experimentc.original129.processor
object GlesGpuCompletion{fun awaitSubmittedWork(label:String,checkGlError:(String)->Unit){android.opengl.GLES30.finish();checkGlError(label)}}
