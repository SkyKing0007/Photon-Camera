#!/usr/bin/env python3
from pathlib import Path
import os,subprocess,tempfile,shutil,sys,hashlib,zipfile
R=Path(__file__).resolve().parent;F=R/'host27008';src=R/'app/src/main';k=src/'java/com/hinnka/mycamera/processor/experimentc/original129';cpp=src/'cpp';jhome=Path(shutil.which('javac')).resolve().parents[1];khome=Path(shutil.which('kotlinc')).resolve().parents[1]
def run(*cmd,cwd=R,env=None):subprocess.run([str(x) for x in cmd],cwd=cwd,env=env,check=True)
# Pin the actual software driver for every test process, independently of display/GPU setup.
def software_env():
 env=dict(os.environ,LP_NUM_THREADS='4',LIBGL_ALWAYS_SOFTWARE='1',EGL_PLATFORM='surfaceless',GALLIUM_DRIVER='llvmpipe',MESA_LOADER_DRIVER_OVERRIDE='swrast')
 for name in ('DISPLAY','WAYLAND_DISPLAY','DRI_PRIME','MESA_GL_VERSION_OVERRIDE','MESA_GLES_VERSION_OVERRIDE','__EGL_VENDOR_LIBRARY_FILENAMES','__EGL_VENDOR_LIBRARY_DIRS','LIBGL_DRIVERS_PATH'):
  env.pop(name,None)
 return env

def compile_bridge(g):
 run('javac','--release','17','-d',g,g/'GLES30.java')
 run('gcc','-shared','-fPIC','-O2','-I'+str(jhome/'include'),'-I'+str(jhome/'include/linux'),g/'gleshost.c','-ldl','-o',g/'libgleshost.so')

def smoke(g,env):
 cmd=['java','-Djava.library.path='+str(g),'-cp',str(g),'android.opengl.GLES30']
 # Reproduce a missing EGL vendor (a deterministic negative, not proof of the exact remote cause).
 bad=dict(env,__EGL_VENDOR_LIBRARY_FILENAMES=str(g/'missing-vendor.json'))
 rejected=subprocess.run(cmd,cwd=R,env=bad,capture_output=True,text=True)
 assert rejected.returncode!=0 and '27008 host EGL' in rejected.stderr and 'failed (EGL error' in rejected.stderr,(rejected.returncode,rejected.stdout,rejected.stderr)
 print('PASS unavailable EGL vendor fails closed with diagnostic',flush=True)
 run(*cmd,env=env)

# The auxiliary PSI syntax checker uses a private Kotlin API. Isolate it on
# the exact tested distribution, never the rolling Actions compiler. The real
# host graph and Android compiler continue to use their original toolchains.
PARSER_SHA='1fc50d805f9809e92de43e91f089cc8618567c1a350faebdabf8a40c5048bee8'
PARSER_URL='https://github.com/JetBrains/kotlin/releases/download/v1.9.0/kotlin-compiler-1.9.0.zip'
def parser_archive():
 supplied=os.environ.get('PHOTON_27008_PARSER_ARCHIVE')
 if supplied:
  archive=Path(supplied).resolve()
 else:
  cache=Path(os.environ.get('RUNNER_TEMP',tempfile.gettempdir()))/'photon-27008-parser'
  cache.mkdir(parents=True,exist_ok=True);archive=cache/'kotlin-compiler-1.9.0.zip'
  if not archive.exists():
   partial=archive.with_suffix('.partial')
   try:
    run('curl','--fail','--location','--retry','3','--connect-timeout','30','--max-time','300','--output',partial,PARSER_URL)
    assert hashlib.sha256(partial.read_bytes()).hexdigest()==PARSER_SHA,'downloaded parser distribution SHA mismatch'
    partial.replace(archive)
   finally:partial.unlink(missing_ok=True)
 assert archive.is_file() and hashlib.sha256(archive.read_bytes()).hexdigest()==PARSER_SHA,'pinned parser distribution SHA mismatch'
 return archive

def kotlin_parser(t,paths):
 archive=parser_archive();home=t/'pinned-parser';home.mkdir()
 with zipfile.ZipFile(archive) as z:z.extractall(home)
 khome=home/'kotlinc';compiler=khome/'lib/kotlin-compiler.jar';assert compiler.is_file(),compiler
 jar=t/'parse.jar';env=dict(os.environ,JAVA_HOME=str(jhome))
 for name in ('KOTLIN_HOME','KOTLIN_RUNNER','KOTLIN_COMPILER','KOTLIN_TOOL','JAVA_OPTS','KOTLIN_OPTS','CLASSPATH','JDK_JAVA_OPTIONS','JAVA_TOOL_OPTIONS','_JAVA_OPTIONS'):
  env.pop(name,None)
 kotlin=['bash',str(khome/'bin/kotlinc')]
 version=subprocess.check_output([*kotlin,'-version'],stderr=subprocess.STDOUT,env=env,text=True)
 assert 'kotlinc-jvm 1.9.0 ' in version,version
 print('PASS SHA-pinned isolated syntax parser '+version.strip(),flush=True)
 run(*kotlin,'-Xjdk-release=17','-classpath',compiler,R/'Parse27008Kotlin.kt','-d',jar,env=env)
 cmd=[str(jhome/'bin/java'),'-cp',str(jar)+':'+str(khome/'lib/*'),'Parse27008KotlinKt']
 good=t/'ValidKotlin27008.kt';good.write_text('fun valid27008() = 27008\n')
 bad=t/'InvalidKotlin27008.kt';bad.write_text('fun invalid27008( {\n')
 run(*cmd,good,env=env)
 rejected=subprocess.run([*cmd,str(bad)],cwd=R,env=env,capture_output=True,text=True)
 assert rejected.returncode!=0 and str(bad) in rejected.stderr and 'IllegalStateException' in rejected.stderr,(rejected.returncode,rejected.stdout,rejected.stderr)
 print('PASS actual Kotlin PSI parser accepts valid and rejects invalid syntax',flush=True)
 if paths:run(*cmd,*paths,env=env)

if sys.argv[1:]==['--egl-preflight']:
 with tempfile.TemporaryDirectory(prefix='27008-egl-') as td:
  g=Path(td)/'gles';shutil.copytree(F/'gles',g);compile_bridge(g);smoke(g,software_env());run('kotlinc','-version')
  changed=(R/'27008_CHANGED_RUNTIME_ALLOWLIST.txt').read_text().splitlines()
  kotlin_parser(Path(td),[R/'handoff_payload_27008'/p for p in changed if p.endswith('.kt')])
 sys.exit(0)
assert not sys.argv[1:],sys.argv[1:]
with tempfile.TemporaryDirectory(prefix='27008-physical-') as td:
 t=Path(td);g=t/'gles';shutil.copytree(F/'gles',g)
 # Reproduce the exact 27008 V1 compiler failure using the pinned Java API contract.
 bad=t/'V1Half.kt';bad.write_text('package android.util\nobject Half{fun toFloat(s:Short)=java.lang.Float.float16ToFloat(s)}\n')
 rejected=subprocess.run(['kotlinc','-Xjdk-release=17',str(bad),'-d',str(t/'bad.jar')],cwd=R,capture_output=True,text=True)
 assert rejected.returncode!=0 and 'float16ToFloat' in rejected.stderr and 'unresolved reference' in rejected.stderr,rejected.stderr
 print('PASS reproduced 27008 V1 JDK 17 unresolved float16ToFloat failure',flush=True)
 compile_bridge(g);smoke(g,software_env())
 files='CalibratedRawNoiseProfile DenoiseStrength GlesGraphicsShader PhotonCoreImagingTuning PhotonSharpenTuning RawNoiseModel RawNoiseProfileSelection'.split();raw='GlesMgcBitmapStrengthMapShader GlesMgcChromaDenoiseShaders GlesMgcDenoise MgcDenoiseTiming GlesMgcLumaDenoiseShaders GlesMgcMeasureMoireShaders GlesMgcRawNoiseTiles Iris26998MgcGpuDenoiseConfig MgcChromaNoiseModel MgcFinishResolution MgcGlesSurfaces MgcLumaNoiseModel MgcRawMaxDenoiseTuning MgcRawStackNoiseObservation MgcSpatialStrengthMap'.split()
 # Exact original predecessor fitting code with only class name changed for independent comparison.
 old=(R/'.photon_27008_work/authority_27007/app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw/MgcRawStackNoiseObservation.kt')
 if old.is_file():assert old.read_text().replace('MgcRawStackNoiseObservation','OriginalNoiseFit')==(g/'OriginalNoiseFit.kt').read_text()
 run('kotlinc','-Xjdk-release=17','-classpath',g,*[k/'processor'/f'{x}.kt' for x in files],*[k/'raw'/f'{x}.kt' for x in raw],*sorted(g.glob('*.kt')),'-include-runtime','-d',g/'graph.jar')
 env=software_env()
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
 changed=(R/'27008_CHANGED_RUNTIME_ALLOWLIST.txt').read_text().splitlines();run('java',F/'ParseJava27008.java',*[R/x for x in changed if x.endswith('.java')]);kotlin_parser(t,[R/x for x in changed if x.endswith('.kt')])
 e=t/'export';shutil.copytree(F/'export',e);build=e/'build';run('cmake','-S',e,'-B',build,'-G','Ninja','-DPHOTON_ROOT='+str(R),'-DCMAKE_BUILD_TYPE=Release');run('cmake','--build',build,'--parallel','4')
 inc=[e,jhome/'include',jhome/'include/linux',cpp/'third_party_26507/libjpeg-turbo/src',build/'jpeg',cpp/'third_party_26507/libultrahdr']
 native=cpp/'iris27008c_export'
 run('g++','-std=c++17','-O2','-shared','-fPIC',*['-I'+str(i) for i in inc],e/'host.cpp',native/'jpeg_export_jni.cpp',native/'jpeg_r_encoder.cpp',e/'old/jpeg_r_encoder.cpp',build/'libuhdr.a',build/'jpeg/libturbojpeg.a',build/'jpeg/libjpeg.a','-pthread','-o',e/'libexporthost.so')
 run('javac','--release','17','-d',e,*e.rglob('*.java'));run('java','-cp',e,'Test',e/'libexporthost.so',e)
print('PASS actual 27008 host numerical, software GLES, orientation, Java/Kotlin syntax and native export tests')
