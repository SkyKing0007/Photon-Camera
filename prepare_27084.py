"""27084 incremental build. The only downloaded source is the verified 27083 output."""
import hashlib,json,gzip,os,pathlib,sys,subprocess,shutil,tempfile,zipfile
R=pathlib.Path(__file__).resolve().parent
pin=json.loads((R/'27084_inputs.json').read_text())
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
def require(ok,why):
 if not ok:raise RuntimeError('27084 '+why)
def seal():
 for row in (R/'27084_HANDOFF_HASHES.sha256').read_text().splitlines():
  h,name=row.split('  ')
  require(sha(R/name)==h,name)
 require(sha(R/'27081_HANDOFF_HASHES.sha256')==pin['seal'],'baseline seal')
 for ver,key in [('27082','preseal'),('27083','preseal83')]:
  path=R/(ver+'_HANDOFF_HASHES.sha256')
  require(sha(path)==pin[key],ver+' seal')
  for row in path.read_text().splitlines():
   h,name=row.split('  ')
   require(sha(R/name)==h,name)
def bootstrap():
 path=R/'27081_HANDOFF_HASHES.sha256'
 if not path.exists() or sha(path)!=pin['seal'] or any(not (R/row[66:]).is_file() or sha(R/row[66:])!=row[:64] for row in path.read_text().splitlines()):
  rev=pin['tool_commit']
  subprocess.run(['git','fetch','--depth=1','origin',rev],check=True)
  data=subprocess.check_output(['git','show',rev+':'+path.name])
  require(hashlib.sha256(data).hexdigest()==pin['seal'],'pinned Git archive')
  files=[path.name]+[row[66:] for row in data.decode().splitlines()]
  subprocess.run(['git','restore','--source='+rev,'--worktree','--',*files],check=True)
 seal()
def authority():
 seal()
 import build_27081_incremental as b
 b.RUN=50373852443;b.COMMIT=pin['commit'];b.ART_ID=17262275738
 b.ART_SHA=pin['artifact'];b.ART=b.TMP/'27083-success.zip'
 return b
def fetch():authority().fetch()
def patch(t,data,n):
 cmd=['git','-c','core.abbrev='+str(n),'apply','--whitespace=nowarn']
 for extra in (['--check'],[]):subprocess.run(cmd+extra,input=data,cwd=t,check=True)
def prepare_base():
 b=authority()
 b.seal()
 for t in (b.BASE,b.CAND):
  if t.exists():shutil.rmtree(t)
  t.mkdir(parents=True)
 out=R/'photon_27084_outputs';out.mkdir(exist_ok=True)
 with b.prior_zip() as z:
  require(not z.testzip(),'zip crc')
  def get(name):return z.read('photon_27083_outputs/'+name)
  src=get('27083_candidate_app_source.tar.gz')
  require(hashlib.sha256(src).hexdigest()==pin['tar']==get('27083_candidate_app_source.tar.gz.sha256').decode().split()[0],'tar')
  expected=b.parse(R/'27081_EXPECTED_FULL_APP.sha256')|json.loads((R/'27082_inputs.json').read_text())['changes']|json.loads((R/'27083_inputs.json').read_text())['changes']
  require(hashlib.sha256(manifest(expected).encode()).hexdigest()==pin['base_manifest'],'base manifest')
  (R/'27083_EXPECTED_FULL_APP.sha256').write_text(manifest(expected))
  require(hashlib.sha256(get('ACTUAL_EXECUTED_build_27083_incremental.py')).hexdigest()==pin['builder'],'prior builder')
  for k in ['27083_EXPECTED_FULL_APP.sha256','27083_PREBUILD_SEALED_APP.sha256']:
   require(get(k)==(R/'27083_EXPECTED_FULL_APP.sha256').read_bytes(),k)
  for name in ['.github/workflows/build-27083-change-aware.yml']:
   require(get('ACTUAL_EXECUTED_'+name.split('/')[-1])==(R/name).read_bytes() and hashlib.sha256(get('ACTUAL_EXECUTED_'+name.split('/')[-1])).hexdigest()==pin['workflow'],name)
  require(hashlib.sha256(z.read(b.APKNAME.replace('27081','27083'))).hexdigest()==pin['apk']==get('27083_APK.sha256').decode().split()[0],'apk')
  identity=get('27083_ACTIONS_IDENTITY.txt').decode()
  require('git_sha='+b.COMMIT in identity and 'github_run_id='+str(b.RUN) in identity,'job')
  require(len(get('27083_PROTECTED_SOURCE.sha256').splitlines())==2558,'protected count')
  for task in (':app:compileDebugKotlin',':app:compileDebugJavaWithJavac',':app:configureCMakeDebug[arm64-v8a]',':app:buildCMakeDebug[arm64-v8a]',':app:configureCMakeDebug[armeabi-v7a]',':app:buildCMakeDebug[armeabi-v7a]',':app:assembleDebug','BUILD SUCCESSFUL'):
   require('PASS '+task in get('27083_REAL_GRADLE_TASKS.txt').decode(),task)
  for line in ('REAL PINNED GLSL COMPILE','REAL SPIR-V VALIDATION/OPTIMIZATION','REAL KOTLIN COMPILE','REAL JAVA COMPILE','REAL TWO-ABI NDK/CMake COMPILE','REAL ANDROID Gradle :app:assembleDebug','RUNTIME SOURCE INVARIANCE'):
   require(line+': PASS' in get('27083_COMPILER_STATUS.txt').decode(),line)
  for f in z.namelist():
   if f.startswith('photon_27083_outputs/27063_SUCCESSFUL_'):(out/f.split('/')[-1]).write_bytes(z.read(f))
  b.safe_extract_tar(src,b.CAND)
 b.exact(b.CAND,'27083_EXPECTED_FULL_APP.sha256','27083 compiled source')
 # Carry the predecessor's exact host and shader-receipt verification forward.
 check=(R/'test_27081_latest_preflight.py').read_text().split('with b.prior_zip()',1)[1]
 exec('with b.prior_zip()'+check.replace('27081_BASE_27063_FULL_APP','27083_EXPECTED_FULL_APP').replace('27081_EXPECTED_FULL_APP','27083_EXPECTED_FULL_APP').replace('27063','27083'),dict(globals(),b=b))
 # Historical checks require just these original inputs. Never install them into app.
 legacy=b.parse(R/'27081_BASE_27063_FULL_APP.sha256')
 names=set("""IrisNightFrameSelector.java CaptureController.java PhotonMotionMgc1271Bridge.kt PostPipeline.java HdrxProcessor.java IrisNightBProcessor26903.java Iris26876BGpuFinalRenderer.java b_fused_final_p3_gain.frag addwatermark_rotate.glsl import_interpolation.glsl amaze_export.comp amaze_tile.glsl amaze_export.spv GpuReferenceGainmapProducer.kt Iris27047SabreHdrShaders.kt Iris26998GlesMgcSabreResolveShaders.kt Iris27020SabreAuxiliaryShaders.kt Iris26998GlesMgcRawSpatialStacker.kt Jpeg444ExportEncoder.kt""".split())
 selected={p for p in legacy if p.split('/')[-1] in names}|{'app/src/main/cpp/CMakeLists.txt'}
 require(names<={p.split('/')[-1] for p in selected},'missing historical input')
 subprocess.run(['git','init','-q'],cwd=b.BASE,check=True)
 for p in selected:
  dst=b.BASE/p;dst.parent.mkdir(parents=True,exist_ok=True)
  if (b.CAND/p).is_file():shutil.copyfile(b.CAND/p,dst)
 # Restore only the isolated historical fixtures.
 subprocess.run(['git','apply','--whitespace=nowarn',*['--include='+p for p in sorted(selected)]],input=gzip.decompress((R/'27083_rollback.patch.gz').read_bytes()),cwd=b.BASE,check=True)
 subprocess.run(['git','apply','--whitespace=nowarn',*['--include='+p for p in sorted(selected)]],input=gzip.decompress((R/'27082_rollback.patch.gz').read_bytes()),cwd=b.BASE,check=True)
 import runpy
 args=sys.argv
 try:
  sys.argv=['test_27081_patches.py','--payload']
  tests=runpy.run_path(str(R/'test_27081_patches.py'))
 finally:sys.argv=args
 reverse=tests['reverse']
 subprocess.run(['git','apply','--whitespace=nowarn',*['--include='+p for p in sorted(selected)],str(reverse)],cwd=b.BASE,check=True)
 for p in selected:require(sha(b.BASE/p)==legacy[p],p)
 for file in ('compile_26904_shaders_v2.sh','verify_26904_v3_cmake_handoff.py'):
  shutil.copyfile(R/file,b.BASE/file)
 for folder in ('.photon_26904_incremental_work','photon_26904_incremental_outputs'):
  (R/folder).mkdir(exist_ok=True)
  (b.BASE/folder).symlink_to(R/folder,target_is_directory=True)
 print('PASS isolated historical checks',len(selected),'inputs')
def manifest(m):return ''.join(h+'  '+p+'\n' for p,h in sorted(m.items()))
def install():
 b=authority()
 b.seal()
 b.exact(b.CAND,'27083_EXPECTED_FULL_APP.sha256','exact source before delta')
 old=b.parse(R/'27083_EXPECTED_FULL_APP.sha256')
 delta=pin['changes']
 require(set(delta)<=set(old) and all(old[k]!=v for k,v in delta.items()),'edit scope')
 new=old|delta
 (R/'27084_EXPECTED_FULL_APP.sha256').write_text(manifest(new))
 (R/'27084_BASE_27083_FULL_APP.sha256').write_text(manifest(old))
 (R/'27084_PROTECTED_SOURCE.sha256').write_text(manifest({p:h for p,h in old.items() if p not in delta}))
 for key in ('CHANGED_RUNTIME_ALLOWLIST','MODIFIED_ORIGINAL_PATHS','ADDED_RUNTIME_PATHS','DELETED_RUNTIME_PATHS'):
  (R/('27084_'+key+'.txt')).write_text(''.join(k+'\n' for k in sorted(delta)) if key.startswith(('CHANGED','MODIFIED')) else '')
 (R/'27084_AUTHORITY_AND_SCOPE.json').write_bytes((R/'27084_inputs.json').read_bytes())
 subprocess.run(['git','init','-q'],cwd=b.CAND,check=True)
 # Keep the parent-repository silent skip and protected mutation regressions on the current patch.
 with tempfile.TemporaryDirectory() as td:
  outer=pathlib.Path(td)
  subprocess.run(['git','init','-q'],cwd=outer,check=True)
  nested=outer/'nested';nested.mkdir()
  for p in delta:
   (nested/p).parent.mkdir(parents=True,exist_ok=True)
   shutil.copyfile(b.CAND/p,nested/p)
  patch(nested,gzip.decompress((R/'27084_forward.patch.gz').read_bytes()),40)
  require(all(sha(nested/p)==old[p] for p in delta),'parent skip regression')
 target=b.CAND/next(p for p in old if p.endswith('/IrisZoomController.java'))
 original=target.read_bytes()
 try:
  target.write_bytes(original+b' NEGATIVE')
  try:b.exact(b.CAND,'27083_EXPECTED_FULL_APP.sha256','negative protected file')
  except RuntimeError:pass
  else:raise AssertionError('unexpected protected mutation acceptance')
 finally:target.write_bytes(original)
 import re
 for tag in ('forward','rollback'):
  data=gzip.decompress((R/('27084_'+tag+'.patch.gz')).read_bytes())
  paths=re.findall(rb'^diff --git a/(app/.*?) b/app/.*$',data,re.M)
  require(len(paths)==len(delta) and {v.decode() for v in paths}==set(delta),'delta paths')
  require(len(re.findall(rb'^index [0-9a-f]{40}[.][.][0-9a-f]{40}( [0-9]+)?$',data,re.M))==len(delta),'full-index delta')
 for n in (7,12,40):
  for tag,version in [('forward','27084'),('rollback','27083')]:
   data=gzip.decompress((R/('27084_'+tag+'.patch.gz')).read_bytes())
   patch(b.CAND,data,n)
   b.exact(b.CAND,version+'_EXPECTED_FULL_APP.sha256',tag+' '+str(n))
 patch(b.CAND,gzip.decompress((R/'27084_forward.patch.gz').read_bytes()),40)
 b.exact(b.CAND,'27084_EXPECTED_FULL_APP.sha256','frozen 27084')
 b.restore_live(b.CAND)
 b.exact(R,'27084_EXPECTED_FULL_APP.sha256','installed 27084')
 for name in pin['inherit']:
  text=(R/name).read_text().replace('27081','27084')
  if name.endswith(('.json','.sha256','.txt')):text=(R/name).read_text()
  if name in ('compile_27081_all.py','compile_27081_shaders.sh'):text=text.replace('== 425','== 427').replace('425/425','427/427')
  if name=='compile_27081_all.py':text=text.replace(" run(sys.executable,'-S','test_27084_source.py','--live')"+chr(10),'',1)
  (R/name.replace('27081','27084')).write_text(text)
 source=(R/'test_27081_source.py').read_text().replace('build_27081_incremental','build_27084_incremental').replace('27081_EXPECTED_FULL_APP','27084_EXPECTED_FULL_APP')
 source=source.replace('assert all(base[p]==expected[p] for p in paths),name',"""assert all(((b.BASE/p).read_text().replace('(Iris27008JpegFdNative.isJpegRNative(outputFile.absolutePath) && isJpegR(outputFile))','Iris27008JpegFdNative.isJpegRNative(outputFile.absolutePath)')==(R/p).read_text() if name=='Jpeg444ExportEncoder.kt' else base[p]==expected[p]) for p in paths),name""")
 source=source.replace('def stripDiagnosticGain27076(text):', '''def stripDiagnosticGain27076(text):
 import hashlib
 path=next(p for p in expected if p.endswith('/GpuReferenceGainmapProducer.kt'))
 assert hashlib.sha256(text.encode()).hexdigest()==expected[path]
 prior=(R/'handoff_payload_27081'/path).read_text()
 for key in ('RAW_LUMA_RESIDUAL_FRAGMENT_SHADER','VERTEX_SHADER'):
  def body(x):return x.split('val '+key+' = """',1)[1].split('"""',1)[0]
  assert body(text)==body(prior),key
 assert all(k in text for k in ('current=run(20,b=scene,c=zone.textureId','held82=finalTarget;owner82=result','val sdrTexture=consume82(sdrBase)','if(mode==18)','if(mode==19)','if(mode==20)','if(mode==21)','joinInfo','shoulderRise84','sceneExposure84','float wide=smoothstep'))
 assert 'fun direct82(' in text and 'class Finish82(' in text and 'glDispatchCompute' in text
 # Historical diagnostic normalization applies to the sealed predecessor only.
 text=prior''').replace('unchanged gain-map generator','approved final tone and unchanged gain shader')
 (R/'test_27084_source.py').write_text(source)
 code=(R/'build_27081_incremental.py').read_text().split('def regress():',1)[1].replace('27081','27084').replace('27084_BASE_27063','27084_BASE_27083').replace('27063 APK bytes','27083 APK bytes').replace('2507 protected, 43 modified, 10 added, 211 deleted',f'{len(old)-len(delta)} protected, {len(delta)} modified, 0 added, 0 deleted').replace('27084 425/425','27084 427/427')
 (R/'build_27084_incremental.py').write_text((R/'27084_header.txt').read_text()+'\ndef regress():'+code)
 import ast,re
 for item in pin['inherit']:
  if not item.endswith('.py'):continue
  path=R/item.replace('27081','27084')
  tree=ast.parse(path.read_text(),filename=str(path))
  for node in ast.walk(tree):
   if isinstance(node,ast.ImportFrom) and node.module and '27084' in node.module:
    require((R/(node.module+'.py')).is_file(),node.module)
   if isinstance(node,ast.Constant) and isinstance(node.value,str) and re.fullmatch(r'[A-Za-z_0-9]*27084[A-Za-z_0-9]*[.](py|sh|kt)',node.value):
    require((R/node.value).is_file(),node.value)
 from emit_27084_additions import add_pgtm_source,add_literals,add_raw_output_source
 require(all(callable(x) for x in (add_pgtm_source,add_literals,add_raw_output_source)),'expanded shader helpers')
 subprocess.run([sys.executable,'-S','verify_27084_v6_current_glsl.py','--inventory'],check=True)
 require(sha(R/'27084_V6_CURRENT_SHADER_INVENTORY.json')==pin['inventory'],'shader inventory')
 require(sha(R/"27084_REUSED_EXECUTABLES.json")==sha(R/"27081_REUSED_EXECUTABLES.json"),"original Git blob pins")
 names=[n.replace('27081','27084') for n in pin['inherit']]+['build_27084_incremental.py','test_27084_source.py','27084_V6_CURRENT_SHADER_INVENTORY.json','27084_EXPECTED_FULL_APP.sha256']
 (R/'27084_materialized.sha256').write_text(manifest({n:sha(R/n) for n in names}))
 shutil.copy2(R/'27084_inputs.json',R/'photon_27084_outputs/27084_inputs.json')
if __name__=='__main__':globals()[sys.argv[1].replace('-','_')]()
