"""27092 incremental build. The only downloaded source is the verified 27091 output."""
import hashlib,json,gzip,os,pathlib,sys,subprocess,shutil,tempfile,zipfile
R=pathlib.Path(__file__).resolve().parent
pin=json.loads((R/'27092_inputs.json').read_text())
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
def require(ok,why):
 if not ok:raise RuntimeError('27092 '+why)
def seal():
 for row in (R/'27092_HANDOFF_HASHES.sha256').read_text().splitlines():
  h,name=row.split('  ')
  require(sha(R/name)==h,name)
 require(sha(R/'27081_HANDOFF_HASHES.sha256')==pin['seal'],'baseline seal')
 for ver,key in [('27082','preseal'),('27083','preseal83'),('27084','preseal84'),('27085','preseal85'),('27086','preseal86'),('27087','preseal87'),('27088','preseal88'),('27089','preseal89'),('27090','preseal90'),('27091','preseal91')]:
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
 b.RUN=52131061236;b.COMMIT=pin['commit'];b.ART_ID=17984728086
 b.ART_SHA=pin['artifact'];b.ART=b.TMP/'27091-success.zip'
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
 out=R/'photon_27092_outputs';out.mkdir(exist_ok=True)
 with b.prior_zip() as z:
  require(not z.testzip(),'zip crc')
  def get(name):return z.read('photon_27091_outputs/'+name)
  src=get('27091_candidate_app_source.tar.gz')
  require(hashlib.sha256(src).hexdigest()==pin['tar']==get('27091_candidate_app_source.tar.gz.sha256').decode().split()[0],'tar')
  expected=b.parse(R/'27081_EXPECTED_FULL_APP.sha256')|json.loads((R/'27082_inputs.json').read_text())['changes']|json.loads((R/'27083_inputs.json').read_text())['changes']|json.loads((R/'27084_inputs.json').read_text())['changes']|json.loads((R/'27085_inputs.json').read_text())['changes']|json.loads((R/'27086_inputs.json').read_text())['changes']|json.loads((R/'27087_inputs.json').read_text())['changes']|json.loads((R/'27088_inputs.json').read_text())['changes']|json.loads((R/'27089_inputs.json').read_text())['changes']|json.loads((R/'27090_inputs.json').read_text())['changes']|json.loads((R/'27091_inputs.json').read_text())['changes']
  require(hashlib.sha256(manifest(expected).encode()).hexdigest()==pin['base_manifest'],'base manifest')
  (R/'27091_EXPECTED_FULL_APP.sha256').write_text(manifest(expected))
  require(hashlib.sha256(get('ACTUAL_EXECUTED_build_27091_incremental.py')).hexdigest()==pin['builder'],'prior builder')
  for k in ['27091_EXPECTED_FULL_APP.sha256','27091_PREBUILD_SEALED_APP.sha256']:
   require(get(k)==(R/'27091_EXPECTED_FULL_APP.sha256').read_bytes(),k)
  for name in ['.github/workflows/build-27091-change-aware.yml']:
   require(get('ACTUAL_EXECUTED_'+name.split('/')[-1])==(R/name).read_bytes() and hashlib.sha256(get('ACTUAL_EXECUTED_'+name.split('/')[-1])).hexdigest()==pin['workflow'],name)
  require(hashlib.sha256(z.read(b.APKNAME.replace('27081','27091'))).hexdigest()==pin['apk']==get('27091_APK.sha256').decode().split()[0],'apk')
  identity=get('27091_ACTIONS_IDENTITY.txt').decode()
  require('git_sha='+b.COMMIT in identity and 'github_run_id='+str(b.RUN) in identity,'job')
  require(len(get('27091_PROTECTED_SOURCE.sha256').splitlines())==2548,'protected count')
  for task in (':app:compileDebugKotlin',':app:compileDebugJavaWithJavac',':app:configureCMakeDebug[arm64-v8a]',':app:buildCMakeDebug[arm64-v8a]',':app:configureCMakeDebug[armeabi-v7a]',':app:buildCMakeDebug[armeabi-v7a]',':app:assembleDebug','BUILD SUCCESSFUL'):
   require('PASS '+task in get('27091_REAL_GRADLE_TASKS.txt').decode(),task)
  for line in ('REAL PINNED GLSL COMPILE','REAL SPIR-V VALIDATION/OPTIMIZATION','REAL KOTLIN COMPILE','REAL JAVA COMPILE','REAL TWO-ABI NDK/CMake COMPILE','REAL ANDROID Gradle :app:assembleDebug','RUNTIME SOURCE INVARIANCE'):
   require(line+': PASS' in get('27091_COMPILER_STATUS.txt').decode(),line)
  for f in z.namelist():
   if f.startswith('photon_27091_outputs/27063_SUCCESSFUL_'):(out/f.split('/')[-1]).write_bytes(z.read(f))
  b.safe_extract_tar(src,b.CAND)
 b.exact(b.CAND,'27091_EXPECTED_FULL_APP.sha256','27091 compiled source')
 # Retain exact historical witnesses; latest 27091 remains the build base.
 gp=next(p for p in expected if p.endswith('/GpuReferenceGainmapProducer.kt'))
 shutil.copyfile(b.CAND/gp,b.TMP/'authority_27091_tone.kt')
 require(sha(b.TMP/'authority_27091_tone.kt')==expected[gp],'27091 exact tone')
 rp=next(p for p in expected if p.endswith('/RawOutputPass.kt'))
 shutil.copyfile(b.CAND/rp,b.TMP/'authority_27091_raw.kt')
 require(sha(b.TMP/'authority_27091_raw.kt')==expected[rp],'27091 exact witness')
 prior90=b.parse(R/'27081_EXPECTED_FULL_APP.sha256')
 for v in ('27082','27083','27084','27085','27086','27087','27088','27089','27090'):
  prior90.update(json.loads((R/(v+'_inputs.json')).read_text())['changes'])
 require(hashlib.sha256(manifest(prior90).encode()).hexdigest()==json.loads((R/'27091_inputs.json').read_text())['base_manifest'],'27090 historical manifest')
 (R/'27090_EXPECTED_FULL_APP.sha256').write_text(manifest(prior90))
 prior89=b.parse(R/'27081_EXPECTED_FULL_APP.sha256')
 for v in ('27082','27083','27084','27085','27086','27087','27088','27089'):
  prior89.update(json.loads((R/(v+'_inputs.json')).read_text())['changes'])
 require(hashlib.sha256(manifest(prior89).encode()).hexdigest()==json.loads((R/'27090_inputs.json').read_text())['base_manifest'],'27089 historical manifest')
 (R/'27089_EXPECTED_FULL_APP.sha256').write_text(manifest(prior89))
 prior88=b.parse(R/'27081_EXPECTED_FULL_APP.sha256')
 for v in ('27082','27083','27084','27085','27086','27087','27088'):
  prior88.update(json.loads((R/(v+'_inputs.json')).read_text())['changes'])
 require(hashlib.sha256(manifest(prior88).encode()).hexdigest()==json.loads((R/'27089_inputs.json').read_text())['base_manifest'],'27088 historical manifest')
 (R/'27088_EXPECTED_FULL_APP.sha256').write_text(manifest(prior88))
 with tempfile.TemporaryDirectory(dir=b.TMP) as td:
  witness_root=pathlib.Path(td)
  subprocess.run(['git','init','-q'],cwd=witness_root,check=True)
  witnesses={next(p for p in expected if p.endswith('/'+filename)):label for filename,label in [('GpuReferenceGainmapProducer.kt','tone.kt'),('Iris27047HdrProjectiveFit.java','fit.java'),('Iris27023RawCalibration.kt','calibration.kt'),('Jpeg444ExportEncoder.kt','jpeg.kt')]}
  for path,label in witnesses.items():
   dst=witness_root/path;dst.parent.mkdir(parents=True,exist_ok=True);shutil.copyfile(b.CAND/path,dst)
  subprocess.run(['git','apply','--whitespace=nowarn',*['--include='+p for p in sorted(witnesses)]],input=gzip.decompress((R/'27091_rollback.patch.gz').read_bytes()),cwd=witness_root,check=True)
  shutil.copyfile(witness_root/gp,b.TMP/'authority_27090_tone.kt')
  require(sha(b.TMP/'authority_27090_tone.kt')==prior90[gp],'27090 exact historical tone')
  subprocess.run(['git','apply','--whitespace=nowarn',*['--include='+p for p in sorted(witnesses)]],input=gzip.decompress((R/'27090_rollback.patch.gz').read_bytes()),cwd=witness_root,check=True)
  subprocess.run(['git','apply','--whitespace=nowarn',*['--include='+p for p in sorted(witnesses)]],input=gzip.decompress((R/'27089_rollback.patch.gz').read_bytes()),cwd=witness_root,check=True)
  for path,label in witnesses.items():
   dst=b.TMP/('authority_27088_'+label);shutil.copyfile(witness_root/path,dst)
   require(sha(dst)==prior88[path],path+' 27088 performance witness')
 
 # Carry the predecessor's exact host and shader-receipt verification forward.
 check=(R/'test_27081_latest_preflight.py').read_text().split('with b.prior_zip()',1)[1]
 exec('with b.prior_zip()'+check.replace('27081_BASE_27063_FULL_APP','27091_EXPECTED_FULL_APP').replace('27081_EXPECTED_FULL_APP','27091_EXPECTED_FULL_APP').replace('27063','27091'),dict(globals(),b=b))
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
 subprocess.run(['git','apply','--whitespace=nowarn',*['--include='+p for p in sorted(selected)]],input=gzip.decompress((R/'27091_rollback.patch.gz').read_bytes()),cwd=b.BASE,check=True)
 subprocess.run(['git','apply','--whitespace=nowarn',*['--include='+p for p in sorted(selected)]],input=gzip.decompress((R/'27090_rollback.patch.gz').read_bytes()),cwd=b.BASE,check=True)
 subprocess.run(['git','apply','--whitespace=nowarn',*['--include='+p for p in sorted(selected)]],input=gzip.decompress((R/'27089_rollback.patch.gz').read_bytes()),cwd=b.BASE,check=True)
 subprocess.run(['git','apply','--whitespace=nowarn',*['--include='+p for p in sorted(selected)]],input=gzip.decompress((R/'27088_rollback.patch.gz').read_bytes()),cwd=b.BASE,check=True)
 # Exact 27087 historical tone required for the previously successful guard.
 prior87=b.parse(R/'27081_EXPECTED_FULL_APP.sha256')
 for v in ('27082','27083','27084','27085','27086','27087'):
  prior87.update(json.loads((R/(v+'_inputs.json')).read_text())['changes'])
 require(hashlib.sha256(manifest(prior87).encode()).hexdigest()==json.loads((R/'27088_inputs.json').read_text())['base_manifest'],'historical 27087 manifest')
 (R/'27087_EXPECTED_FULL_APP.sha256').write_text(manifest(prior87))
 shutil.copyfile(b.BASE/gp,b.TMP/'authority_27087_tone.kt')
 require(sha(b.TMP/'authority_27087_tone.kt')==prior87[gp],'27087 historical tone')
 subprocess.run(['git','apply','--whitespace=nowarn',*['--include='+p for p in sorted(selected)]],input=gzip.decompress((R/'27087_rollback.patch.gz').read_bytes()),cwd=b.BASE,check=True)
 subprocess.run(['git','apply','--whitespace=nowarn',*['--include='+p for p in sorted(selected)]],input=gzip.decompress((R/'27086_rollback.patch.gz').read_bytes()),cwd=b.BASE,check=True)
 subprocess.run(['git','apply','--whitespace=nowarn',*['--include='+p for p in sorted(selected)]],input=gzip.decompress((R/'27085_rollback.patch.gz').read_bytes()),cwd=b.BASE,check=True)
 subprocess.run(['git','apply','--whitespace=nowarn',*['--include='+p for p in sorted(selected)]],input=gzip.decompress((R/'27084_rollback.patch.gz').read_bytes()),cwd=b.BASE,check=True)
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
 b.exact(b.CAND,'27091_EXPECTED_FULL_APP.sha256','exact source before delta')
 old=b.parse(R/'27091_EXPECTED_FULL_APP.sha256')
 delta=pin['changes']
 require(set(delta)<=set(old) and all(old[k]!=v for k,v in delta.items()),'edit scope')
 new=old|delta
 require(hashlib.sha256(manifest(new).encode()).hexdigest()==pin['candidate_manifest'],'approved candidate manifest')
 (R/'27092_EXPECTED_FULL_APP.sha256').write_text(manifest(new))
 (R/'27092_BASE_27091_FULL_APP.sha256').write_text(manifest(old))
 (R/'27092_PROTECTED_SOURCE.sha256').write_text(manifest({p:h for p,h in old.items() if p not in delta}))
 for key in ('CHANGED_RUNTIME_ALLOWLIST','MODIFIED_ORIGINAL_PATHS','ADDED_RUNTIME_PATHS','DELETED_RUNTIME_PATHS'):
  (R/('27092_'+key+'.txt')).write_text(''.join(k+'\n' for k in sorted(delta)) if key.startswith(('CHANGED','MODIFIED')) else '')
 (R/'27092_AUTHORITY_AND_SCOPE.json').write_bytes((R/'27092_inputs.json').read_bytes())
 subprocess.run(['git','init','-q'],cwd=b.CAND,check=True)
 # Keep the parent-repository silent skip and protected mutation regressions on the current patch.
 with tempfile.TemporaryDirectory() as td:
  outer=pathlib.Path(td)
  subprocess.run(['git','init','-q'],cwd=outer,check=True)
  nested=outer/'nested';nested.mkdir()
  for p in delta:
   (nested/p).parent.mkdir(parents=True,exist_ok=True)
   shutil.copyfile(b.CAND/p,nested/p)
  patch(nested,gzip.decompress((R/'27092_forward.patch.gz').read_bytes()),40)
  require(all(sha(nested/p)==old[p] for p in delta),'parent skip regression')
 target=b.CAND/next(p for p in old if p.endswith('/IrisZoomController.java'))
 original=target.read_bytes()
 try:
  target.write_bytes(original+b' NEGATIVE')
  try:b.exact(b.CAND,'27091_EXPECTED_FULL_APP.sha256','negative protected file')
  except RuntimeError:pass
  else:raise AssertionError('unexpected protected mutation acceptance')
 finally:target.write_bytes(original)
 import re
 for tag in ('forward','rollback'):
  data=gzip.decompress((R/('27092_'+tag+'.patch.gz')).read_bytes())
  paths=re.findall(rb'^diff --git a/(app/.*?) b/app/.*$',data,re.M)
  require(len(paths)==len(delta) and {v.decode() for v in paths}==set(delta),'delta paths')
  require(len(re.findall(rb'^index [0-9a-f]{40}[.][.][0-9a-f]{40}( [0-9]+)?$',data,re.M))==len(delta),'full-index delta')
 for n in (7,12,40):
  for tag,version in [('forward','27092'),('rollback','27091')]:
   data=gzip.decompress((R/('27092_'+tag+'.patch.gz')).read_bytes())
   patch(b.CAND,data,n)
   b.exact(b.CAND,version+'_EXPECTED_FULL_APP.sha256',tag+' '+str(n))
 patch(b.CAND,gzip.decompress((R/'27092_forward.patch.gz').read_bytes()),40)
 b.exact(b.CAND,'27092_EXPECTED_FULL_APP.sha256','frozen 27092')
 b.restore_live(b.CAND)
 b.exact(R,'27092_EXPECTED_FULL_APP.sha256','installed 27092')
 require((R/'app/version.properties').read_text()=='VERSION_MAJOR=0\nVERSION_MINOR=9726440\nVERSION_NAME=0.9727092\nVERSION_BUILD=27092\n','build version')
 for name in pin['inherit']:
  text=(R/name).read_text().replace('27081','27092')
  if name.endswith(('.json','.sha256','.txt')):text=(R/name).read_text()
  if name=='test_27081_lkr_host.py':
   # V2: only the existing RAW-ingress fixture is adapted to the approved NORMAL/LONG contract.
   # The sealed replacement is compared to the predecessor outside that fixture.
   corrected=(R/'test_27092_lkr_host.py').read_text()
   begin="(a/'RawIngress27041.kt').write_text("
   end="\nburst=R/"
   require(text.count(begin)==corrected.count(begin)==1 and text.count(end)==corrected.count(end)==1,'RAW ingress fixture boundaries')
   require(text[:text.index(begin)]==corrected[:corrected.index(begin)] and text[text.index(end):]==corrected[corrected.index(end):],'unrelated host checks changed')
   continue
  if name in ('27081_EXPANDED_SHADER.sha256','test_27081_hdr_host.py','test_27081_short_semantics.py'):continue
  if name in ('compile_27081_all.py','compile_27081_shaders.sh'):text=text.replace('== 425','== 428').replace('425/425','428/428')
  if name in ('compile_27081_all.py','compile_27081_shaders.sh'):text=text.replace('== 162','== 161')
  if name=='emit_27081_additions.py':
   # The actual new RawSrgb fragment must be linked as well as statically compiled.
   marker=" (out/'RawLinearUintToFloatPass27023.comp').write_text(literal(raw/'RawLinearUintToFloatPass.kt','COMPUTE_SHADER'))"
   require(text.count(marker)==1,'literal emitter marker')
   text=text.replace(marker,marker+"\n (out/'RawSrgbPass27092.frag').write_text(literal(raw/'RawSrgbPass.kt','FRAGMENT_SHADER'))\n (out/'RawSrgbPass27092.vert').write_text(literal(raw/'RawFullscreenQuad.kt','VERTEX_SHADER'))")
  if name=='compile_27081_all.py':text=text.replace(" run(sys.executable,'-S','test_27092_source.py','--live')"+chr(10),'',1)
  (R/name.replace('27081','27092')).write_text(text)
 code=(R/'build_27081_incremental.py').read_text().split('def regress():',1)[1].replace('27081','27092').replace('27092_BASE_27063','27092_BASE_27091').replace('27063 APK bytes','27091 APK bytes').replace('2507 protected, 43 modified, 10 added, 211 deleted',f'{len(old)-len(delta)} protected, {len(delta)} modified, 0 added, 0 deleted').replace('27092 425/425','27092 428/428')
 code=code.replace(" subprocess.run([sys.executable,'-S','test_27092_source.py','--live'],cwd=R,check=True)"," subprocess.run([sys.executable,'-S','test_27092_source.py','--live'],cwd=R,check=True)\n subprocess.run([sys.executable,'-S','test_27092_dump_direct_host.py'],cwd=R,check=True)\n subprocess.run([sys.executable,'-S','test_27092_corrections.py'],cwd=R,check=True)\n subprocess.run([sys.executable,'-S','test_27092_highlights.py'],cwd=R,check=True)\n subprocess.run([sys.executable,'-S','test_27092_performance.py'],cwd=R,check=True)\n subprocess.run([sys.executable,'-S','test_27092_reliability.py'],cwd=R,check=True)",1)
 code=code.replace("('writeNative','writeJpegRNative','isJpegRNative')","('writeNative','writeJpegRNative','isJpegRNative','readRgba27089')")
 (R/'build_27092_incremental.py').write_text((R/'27092_header.txt').read_text()+'\ndef regress():'+code)
 import ast,re
 for item in pin['inherit']:
  if not item.endswith('.py'):continue
  path=R/item.replace('27081','27092')
  tree=ast.parse(path.read_text(),filename=str(path))
  for node in ast.walk(tree):
   if isinstance(node,ast.ImportFrom) and node.module and '27092' in node.module:
    require((R/(node.module+'.py')).is_file(),node.module)
   if isinstance(node,ast.Constant) and isinstance(node.value,str) and re.fullmatch(r'[A-Za-z_0-9]*27092[A-Za-z_0-9]*[.](py|sh|kt)',node.value):
    require((R/node.value).is_file(),node.value)
 from emit_27092_additions import add_pgtm_source,add_literals,add_raw_output_source
 require(all(callable(x) for x in (add_pgtm_source,add_literals,add_raw_output_source)),'expanded shader helpers')
 subprocess.run([sys.executable,'-S','verify_27092_v6_current_glsl.py','--inventory'],check=True)
 require(sha(R/'27092_V6_CURRENT_SHADER_INVENTORY.json')==pin['inventory'],'shader inventory')
 require(sha(R/"27092_REUSED_EXECUTABLES.json")==sha(R/"27081_REUSED_EXECUTABLES.json"),"original Git blob pins")
 names=[n.replace('27081','27092') for n in pin['inherit']]+['build_27092_incremental.py','test_27092_source.py','test_27092_dump_direct_host.py','test_27092_corrections.py','test_27092_highlights.py','test_27092_performance.py','test_27092_reliability.py','27092_V6_CURRENT_SHADER_INVENTORY.json','27092_EXPECTED_FULL_APP.sha256']
 (R/'27092_materialized.sha256').write_text(manifest({n:sha(R/n) for n in names}))
 shutil.copy2(R/'27092_inputs.json',R/'photon_27092_outputs/27092_inputs.json')
if __name__=='__main__':globals()[sys.argv[1].replace('-','_')]()
