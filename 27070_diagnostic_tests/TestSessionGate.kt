package com.hinnka.mycamera.processor.experimentc.original129.raw
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
fun main(){
 val gate=Iris27070SessionGate();val a="A";val b="B";val first=Any();val next=Any()
 check(!gate.busy());check(gate.reserve(a));check(!gate.reserve(b));check(!gate.restore(b));check(gate.claim(a,first));check(!gate.claim(a,next));check(!gate.claim(b,next))
 check(gate.finishCapture(a,true));check(gate.busy());check(!gate.reserve(b));gate.finishWorker(a,next,false);check(gate.ownsWorker(a,first));gate.finishWorker(a,first,true);check(gate.busy());check(gate.restore(a));check(gate.claim(a,next));gate.finishWorker(a,first,false);check(gate.ownsWorker(a,next));gate.finishWorker(a,next,false);check(!gate.busy())
 check(gate.reserve(b));check(!gate.finishCapture(a,false));gate.finishWorker(a,first,false);check(gate.capturing(b));check(gate.finishCapture(b,false));check(!gate.busy())
 check(gate.restore(a));check(gate.busy());check(!gate.reserve(b));check(gate.abandonReady(a));check(!gate.busy())
 check(gate.reserve(a));check(gate.claim(a,first));gate.finishWorker(a,first,false);check(gate.capturing(a));check(gate.finishCapture(a,true));check(gate.restore(a));check(gate.claim(a,next));gate.finishWorker(a,next,false);check(!gate.busy())
 repeat(100){round->
  val start=CountDownLatch(1);val count=AtomicInteger();val threads=(0..7).map{i->Thread{start.await();if(gate.reserve("$round-$i"))count.incrementAndGet()}}
  threads.forEach{it.start()};start.countDown();threads.forEach{it.join()};check(count.get()==1)
  val owner=(0..7).map{"$round-$it"}.single{gate.capturing(it)};check(gate.finishCapture(owner,false));check(!gate.busy())
 }
 println("PASS capture ownership, duplicate and stale worker rejection, interruption/recovery state, 100 concurrent admission rounds (actual Kotlin gate)")
}
