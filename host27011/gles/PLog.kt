package com.hinnka.mycamera.processor.experimentc.original129.utils
object PLog{fun i(tag:String,message:String)=println("$tag: $message");fun e(tag:String,message:String,error:Throwable?=null){println("$tag: $message");error?.printStackTrace()}}
