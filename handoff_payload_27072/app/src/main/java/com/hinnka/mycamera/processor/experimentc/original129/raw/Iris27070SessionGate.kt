package com.hinnka.mycamera.processor.experimentc.original129.raw

/** One shutter reservation and one archive worker. A durable ready job owns admission
 * even with no worker. Callers serialize disk discovery with transitions; callbacks are
 * always posted after a transition, never called synchronously under this monitor. */
internal class Iris27070SessionGate {
    private var id:String?=null
    private var capturing=false
    private var worker:Any?=null
    private var ready=false
    @Synchronized fun busy()=id!=null
    @Synchronized fun capturing(job:String)=id==job&&capturing
    @Synchronized fun ownsWorker(job:String,token:Any)=id==job&&worker===token
    @Synchronized fun hasWorker(job:String)=id==job&&worker!=null
    @Synchronized fun reserve(job:String):Boolean {
        if(id!=null)return false
        id=job;capturing=true;ready=false;return true
    }
    @Synchronized fun restore(job:String):Boolean {
        if(id!=null)return id==job&&!capturing&&worker==null&&ready
        id=job;ready=true;return true
    }
    @Synchronized fun claim(job:String,token:Any):Boolean {
        if(id!=job||worker!=null||(!capturing&&!ready))return false
        worker=token;return true
    }
    @Synchronized fun finishCapture(job:String,durable:Boolean):Boolean {
        if(id!=job||!capturing)return false
        capturing=false;ready=durable;clearIfIdle();return true
    }
    @Synchronized fun finishWorker(job:String,token:Any,durable:Boolean) {
        if(id!=job||worker!==token)return
        worker=null;ready=durable;clearIfIdle()
    }
    @Synchronized fun abandonReady(job:String):Boolean {
        if(id!=job||capturing||worker!=null||!ready)return false
        ready=false;clearIfIdle();return true
    }
    private fun clearIfIdle(){if(!capturing&&worker==null&&!ready)id=null}
}
