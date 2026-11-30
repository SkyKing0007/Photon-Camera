#!/usr/bin/env python3
from pathlib import Path
import os,subprocess,tempfile,shutil
R=Path(__file__).resolve().parent;F=R/'host27008';src=R/'app/src/main';k=src/'java/com/hinnka/mycamera/processor/experimentc/original129';cpp=src/'cpp';jhome=Path(shutil.which('javac')).resolve().parents[1];khome=Path(shutil.which('kotlinc')).resolve().parents[1]
def run(*cmd,cwd=R,env=None):subprocess.run([str(x) for x in cmd],cwd=cwd,env=env,check=True)
with tempfile.TemporaryDirectory(prefix='27008-physical-') as td:
 t=Path(td);g=t/'gles';shutil.copytree(F/'gles',g)
 # Reproduce the exact 27008 V1 compiler failure using the pinned Java API contract.
 bad=t/'V1Half.kt';bad.write_text('package android.util\nobject Half{fun toFloat(s:Short)=java.lang.Float.float16ToFloat(s)}\n')
 rejected=subprocess.run(['kotlinc','-Xjdk-release=17',str(bad),'-d',str(t/'bad.jar')],cwd=R,capture_output=True,text=True)
 assert rejected.returncode!=0 and 'float16ToFloat' in rejected.stderr and 'unresolved reference' in rejected.stderr,rejected.stderr
 print('PASS reproduced 27008 V1 JDK 17 unresolved float16ToFloat failure',flush=True)
 run('javac','--release','17','-d',g,g/'GLES30.java')
 run('gcc','-shared','-fPIC','-O2','-I'+str(jhome/'include'),'-I'+str(jhome/'include/linux'),g/'gleshost.c','-ldl','-o',g/'libgleshost.so')
 files='CalibratedRawNoiseProfile DenoiseStrength GlesGraphicsShader PhotonCoreImagingTuning PhotonSharpenTuning RawNoiseModel RawNoiseProfileSelection'.split();raw='GlesMgcBitmapStrengthMapShader GlesMgcChromaDenoiseShaders GlesMgcDenoise MgcDenoiseTiming GlesMgcLumaDenoiseShaders GlesMgcMeasureMoireShaders GlesMgcRawNoiseTiles Iris26998MgcGpuDenoiseConfig MgcChromaNoiseModel MgcFinishResolution MgcGlesSurfaces MgcLumaNoiseModel MgcRawMaxDenoiseTuning MgcRawStackNoiseObservation MgcSpatialStrengthMap'.split()
 # Exact original predecessor fitting code with only class name changed for independent comparison.
 old=(R/'.photon_27008_work/authority_27007/app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw/MgcRawStackNoiseObservation.kt')
 if old.is_file():assert old.read_text().replace('MgcRawStackNoiseObservation','OriginalNoiseFit')==(g/'OriginalNoiseFit.kt').read_text()
 run('kotlinc','-Xjdk-release=17','-classpath',g,*[k/'processor'/f'{x}.kt' for x in files],*[k/'raw'/f'{x}.kt' for x in raw],*sorted(g.glob('*.kt')),'-include-runtime','-d',g/'graph.jar')
 env=dict(os.environ,LP_NUM_THREADS='4',LIBGL_ALWAYS_SOFTWARE='1')
 prefix=['java','-Djava.library.path='+str(g),'-cp',str(g/'graph.jar')+':'+str(g)]
 run(*prefix,'android.util.HalfKt',env=env)
 run(*prefix,'com.hinnka.mycamera.processor.experimentc.original129.raw.TestFitKt',env=env)
 run(*prefix,'com.hinnka.mycamera.processor.experimentc.original129.raw.TestGraphKt',src/'assets',env=env)
 # Default first pass must equal 27007 at all three measured input SNRs, not its redundant downstream pass.
 predecessor=R/'.photon_27008_work/authority_27007/app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129'
 if predecessor.is_dir():
  orig=g/'OldDefaultRun.kt';orig.write_text((g/'TestDefault.kt').read_text().replace(',MgcDenoiseTiming(true)','').replace(',adjustablePhoto27008=photo',''))
  oldjar=g/'old-default.jar';run('kotlinc','-Xjdk-release=17','-classpath',g,*[predecessor/'processor'/f'{x}.kt' for x in files],*[predecessor/'raw'/f'{x}.kt' for x in raw if x!='MgcDenoiseTiming'],*[g/x for x in ('Completion.kt','Context.kt','Debug.kt','Half.kt','PLog.kt','RawMetadata.kt')],orig,'-include-runtime','-d',oldjar)
  def hashes(jar,main,assets):
   out=subprocess.check_output(['java','-Djava.library.path='+str(g),'-cp',str(jar)+':'+str(g),'com.hinnka.mycamera.processor.experimentc.original129.raw.'+main,str(assets)],cwd=R,env=env,text=True);return [x for x in out.splitlines() if x.startswith('DEFAULT_CHROMA_SHA ')]
  a=hashes(oldjar,'OldDefaultRunKt',R/'.photon_27008_work/authority_27007/app/src/main/assets');b=hashes(g/'graph.jar','TestDefaultKt',src/'assets');assert len(a)==6 and a==b;print('PASS 6/6 default Photo 1.00 and legacy Night 0.50 first-pass pixel SHA exact')

 o=t/'orientation';shutil.copytree(F/'orientation',o)
 run('javac','--release','17','-d',o,*o.rglob('*.java'),src/'java/com/particlesdevs/photoncamera/settings/Iris27008ExternalLensSettings.java');run('java','-ea','-cp',o,'TestOrientation')
 changed=(R/'27008_CHANGED_RUNTIME_ALLOWLIST.txt').read_text().splitlines();run('java',F/'ParseJava27008.java',*[R/x for x in changed if x.endswith('.java')]);run('kotlinc','-classpath',khome/'lib/kotlin-compiler.jar',R/'Parse27008Kotlin.kt','-d',t/'parse.jar');run('java','-cp',str(t/'parse.jar')+':'+str(khome/'lib/*'),'Parse27008KotlinKt',*[R/x for x in changed if x.endswith('.kt')])
 e=t/'export';shutil.copytree(F/'export',e);build=e/'build';run('cmake','-S',e,'-B',build,'-G','Ninja','-DPHOTON_ROOT='+str(R),'-DCMAKE_BUILD_TYPE=Release');run('cmake','--build',build,'--parallel','4')
 inc=[e,jhome/'include',jhome/'include/linux',cpp/'third_party_26507/libjpeg-turbo/src',build/'jpeg',cpp/'third_party_26507/libultrahdr']
 native=cpp/'iris27008c_export'
 run('g++','-std=c++17','-O2','-shared','-fPIC',*['-I'+str(i) for i in inc],e/'host.cpp',native/'jpeg_export_jni.cpp',native/'jpeg_r_encoder.cpp',e/'old/jpeg_r_encoder.cpp',build/'libuhdr.a',build/'jpeg/libturbojpeg.a',build/'jpeg/libjpeg.a','-pthread','-o',e/'libexporthost.so')
 run('javac','--release','17','-d',e,*e.rglob('*.java'));run('java','-cp',e,'Test',e/'libexporthost.so',e)
print('PASS actual 27008 host numerical, software GLES, orientation, Java/Kotlin syntax and native export tests')
