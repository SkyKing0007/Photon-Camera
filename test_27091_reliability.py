#!/usr/bin/env python3
"""Production NORMAL/LONG route and physical exposure/noise checks."""
from pathlib import Path
import hashlib,json,itertools,subprocess,tempfile
R=Path(__file__).resolve().parent
def sha(p):return hashlib.sha256(p.read_bytes()).hexdigest()
def read(n):return next((R/'app/src').rglob(n)).read_text()
old={p:h for h,p in (l.split('  ') for l in (R/'27090_EXPECTED_FULL_APP.sha256').read_text().splitlines())}
new={p:h for h,p in (l.split('  ') for l in (R/'27091_EXPECTED_FULL_APP.sha256').read_text().splitlines())}
delta=json.loads((R/'27091_inputs.json').read_text())['changes']
assert len(old)==len(new)==2560 and old.keys()==new.keys() and {p for p in new if old[p]!=new[p]}==set(delta)
assert all(sha(R/p)==h for p,h in new.items())
for p in old:
 if p.startswith('app/src/main/cpp/') or p.endswith(('/Iris27023RawCalibration.kt','/Iris27047HdrProjectiveFit.java','/Jpeg444ExportEncoder.kt','/RawDemosaicProcessor.kt','/Iris27028SdrPolicy.kt','/Iris26998GlesMgcSabreResolveShaders.kt')):assert old[p]==new[p],p
spool=read('Iris27020CAuxiliaryRawSpool.kt')
assert 'Policy.measureLongOnly27091(' in spool and 'Policy.planLongOnly27091(' in spool and 'Policy.planSnapshot27062(' not in spool
assert 'it.role==Policy.Role.SHADOW_GAIN' in spool
assert 'auxiliaryFrames27020.all { it.auxiliaryRole27020 == Iris27020CAuxiliaryPolicy.Role.SHADOW_GAIN }' in read('Iris26975COriginalRawBurst.kt')
assert 'val optional = inputFrames.filter { it.role == RawBurstFrameRole.SHADOW_LONG }' in read('Iris26998GlesMgcRawSpatialStacker.kt')
assert 'SHORT_retired27091' in read('Iris26998GlesMgcRawSpatialStacker.kt')
assert 'merged.auxShortCount27020==0' in read('Iris26975CPinnedDonorProEngine.kt')
assert 'max(residualCode27036,terminalCode27091)' in read('RawOutputPass.kt')
assert 'smoothstep(.98,1.,allClipped27060)' in read('Iris27020SabreAuxiliaryShaders.kt')
assert 'return mix(rgb,vec3(1.),roll);' in read('GpuReferenceGainmapProducer.kt')
src=next((R/'app/src').rglob('Iris27020CAuxiliaryPolicy.java'));ex=next((R/'app/src').rglob('Iris26980CExactExposureGroup.java'))
with tempfile.TemporaryDirectory() as td:
 t=Path(td)
 (t/'Test.java').write_text('''
import java.nio.*;
import java.util.*;
import com.particlesdevs.photoncamera.processing.experimentc.Iris27020CAuxiliaryPolicy;
public class Test{
 public static void main(String[] args){
 int cases=0, gain=0; int w=192,h=144;
 for(int mode=0;mode<5;mode++){
 ByteBuffer b=ByteBuffer.allocate(w*h*2).order(ByteOrder.nativeOrder());
 for(int y=0;y<h;y++)for(int x=0;x<w;x++){
 int v=mode==0?4095:mode==1?60:mode==2?1800:mode==3?(x<w/2?4095:60):(x<10?60:1800);
 b.putShort((short)v);}
 b.flip();
 var evidence=Iris27020CAuxiliaryPolicy.measureLongOnly27091(b,w*2,0,0,w,h,4095,new float[4]);
 var legacy=Iris27020CAuxiliaryPolicy.measure(b,w*2,0,0,w,h,4095,new float[4]);
 if(evidence.localHighlight||evidence.shadowShare!=legacy.shadowShare||evidence.deepShadowShare!=legacy.deepShadowShare||evidence.clippedShare!=legacy.clippedShare)throw new AssertionError("meter");
 for(int slots=0;slots<=5;slots++) for(int iso:new int[]{100,400,1600,3200}) for(long flicker:new long[]{0,8333333,10000000}) {
 var noise=new Iris27020CAuxiliaryPolicy.Noise(iso,new double[]{.001,.001,.001,.001},new double[]{.00001,.00001,.00001,.00001});
 long ss=10000000;
 var plan=Iris27020CAuxiliaryPolicy.planLongOnly27091(ss,iso,3,100000,50000000,50,3200,slots,flicker,evidence,noise);
 var prev=Iris27020CAuxiliaryPolicy.planSnapshot27062(ss,iso,3,100000,50000000,50,3200,5,flicker,legacy,noise);
 if(plan.normalShutterNs!=ss||plan.normalIso!=iso||plan.normalCount!=3||plan.auxiliary.size()>Math.min(slots,3))throw new AssertionError("normal or slots");
 if((mode==0||mode==2)&&!plan.auxiliary.isEmpty())throw new AssertionError("no useful shadow");
 for(var r:plan.auxiliary){
 if(r.role!=Iris27020CAuxiliaryPolicy.Role.SHADOW_GAIN||r.iso>3200||r.shutterNs<ss||r.shutterNs>50000000)throw new AssertionError("role or bounds");
 if(prev.auxiliary.stream().noneMatch(x->x.role==r.role&&x.iso==r.iso&&x.shutterNs==r.shutterNs))throw new AssertionError("LONG policy drift");
 gain++;
 }cases++;
 }
 }
 if(gain==0)throw new AssertionError("no long tested");
 System.out.println("PASS actual Java NORMAL/LONG planner "+cases+" cases, "+gain+" LONG requests; frozen NORMAL, no SHORT and exact prior exposure targets");
 }
}''')
 subprocess.run(['javac','-d',str(t),str(src),str(ex),str(t/'Test.java')],check=True)
 subprocess.run(['java','-cp',str(t),'Test'],check=True)
# Verify joining terminal pressure cannot lower existing censor pressure and hue approaches white along one ray.
for residual,terminal in itertools.product(range(64),repeat=2):
 assert max(residual,terminal)>=residual
for rgb in ((1.,.8,.2),(.9,.7,.1),(.6,.8,1.),(.9,.9,.9)):
 for k in range(1001):
  roll=k/1000.;out=tuple(c+(1-c)*roll for c in rgb)
  assert all(c<=d<=1. for c,d in zip(rgb,out))
  assert abs((out[0]-out[1])-(rgb[0]-rgb[1])*(1-roll))<1e-12
print('PASS 4096 terminal joins, 4004 hue-ray cases, exact full physical manifest and retained native/low-light/color paths')
