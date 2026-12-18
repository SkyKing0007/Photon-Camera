"""27082 incremental build. The only downloaded source is the verified 27081 output."""
import hashlib,json,gzip,os,pathlib,sys,subprocess,shutil,tempfile,zipfile
R=pathlib.Path(__file__).resolve().parent
pin=json.loads((R/'27082_inputs.json').read_text())
sha=lambda p:hashlib.sha256(p.read_bytes()).hexdigest()
def require(ok,why):
 if not ok:raise RuntimeError('27082 '+why)
def seal():
 for row in (R/'27082_HANDOFF_HASHES.sha256').read_text().splitlines():
  h,name=row.split('  ')
  require(sha(R/name)==h,name)
 require(sha(R/'27081_HANDOFF_HASHES.sha256')==pin['seal'],'baseline seal')
def bootstrap():
 path=R/'27081_HANDOFF_HASHES.sha256'
 if not path.exists() or sha(path)!=pin['seal'] or any(not (R/row[66:]).is_file() or sha(R/row[66:])!=row[:64] for row in path.read_text().splitlines()):
  rev=pin['commit']
  subprocess.run(['git','fetch','--depth=1','origin',rev],check=True)
  data=subprocess.check_output(['git','show',rev+':'+path.name])
  require(hashlib.sha256(data).hexdigest()==pin['seal'],'pinned Git archive')
  files=[path.name]+[row[66:] for row in data.decode().splitlines()]
  subprocess.run(['git','restore','--source='+rev,'--worktree','--',*files],check=True)
 seal()
def authority():
 seal()
 import build_27081_incremental as b
 b.RUN=50229847750;b.COMMIT=pin['commit'];b.ART_ID=17197738567
 b.ART_SHA=pin['artifact'];b.ART=b.TMP/'27081-success.zip'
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
 out=R/'photon_27082_outputs';out.mkdir(exist_ok=True)
 with b.prior_zip() as z:
  require(not z.testzip(),'zip crc')
  def get(name):return z.read('photon_27081_outputs/'+name)
  src=get('27081_candidate_app_source.tar.gz')
  require(hashlib.sha256(src).hexdigest()==pin['tar']==get('27081_candidate_app_source.tar.gz.sha256').decode().split()[0],'tar')
  for k in ['27081_EXPECTED_FULL_APP.sha256','27081_PREBUILD_SEALED_APP.sha256']:
   require(get(k)==(R/'27081_EXPECTED_FULL_APP.sha256').read_bytes(),k)
  for name in ['build_27081_incremental.py','.github/workflows/build-27081-change-aware.yml']:
   require(get('ACTUAL_EXECUTED_'+name.split('/')[-1])==(R/name).read_bytes(),name)
  require(hashlib.sha256(z.read(b.APKNAME)).hexdigest()==pin['apk']==get('27081_APK.sha256').decode().split()[0],'apk')
  identity=get('27081_ACTIONS_IDENTITY.txt').decode()
  require('git_sha='+b.COMMIT in identity and 'github_run_id='+str(b.RUN) in identity,'job')
  require(len(get('27081_PROTECTED_SOURCE.sha256').splitlines())==2507,'protected count')
  for task in (':app:compileDebugKotlin',':app:compileDebugJavaWithJavac',':app:configureCMakeDebug[arm64-v8a]',':app:buildCMakeDebug[arm64-v8a]',':app:configureCMakeDebug[armeabi-v7a]',':app:buildCMakeDebug[armeabi-v7a]',':app:assembleDebug','BUILD SUCCESSFUL'):
   require('PASS '+task in get('27081_REAL_GRADLE_TASKS.txt').decode(),task)
  for line in ('REAL PINNED GLSL COMPILE','REAL SPIR-V VALIDATION/OPTIMIZATION','REAL KOTLIN COMPILE','REAL JAVA COMPILE','REAL TWO-ABI NDK/CMake COMPILE','REAL ANDROID Gradle :app:assembleDebug','RUNTIME SOURCE INVARIANCE'):
   require(line+': PASS' in get('27081_COMPILER_STATUS.txt').decode(),line)
  for f in z.namelist():
   if f.startswith('photon_27081_outputs/27063_SUCCESSFUL_'):(out/f.split('/')[-1]).write_bytes(z.read(f))
  b.safe_extract_tar(src,b.CAND)
 b.exact(b.CAND,'27081_EXPECTED_FULL_APP.sha256','27081 compiled source')
 b.restore_live(b.CAND)
 # Carry the predecessor's exact host and shader-receipt verification forward.
 check=(R/'test_27081_latest_preflight.py').read_text().split('with b.prior_zip()',1)[1]
 exec('with b.prior_zip()'+check.replace('27081_BASE_27063_FULL_APP','27081_EXPECTED_FULL_APP').replace('27063','27081'),dict(globals(),b=b))
 # Isolated historical regression fixture only. Never a build input.
 from restore_27081_patches import unpack
 shutil.copytree(b.CAND/'app',b.BASE/'app')
 subprocess.run(['git','init','-q'],cwd=b.BASE,check=True)
 with tempfile.TemporaryDirectory() as td:patch(b.BASE,unpack(td)[1].read_bytes(),40)
 b.exact(b.BASE,'27081_BASE_27063_FULL_APP.sha256','historical fixture')
 b.restore_live(b.BASE)
def manifest(m):return ''.join(h+'  '+p+'\n' for p,h in sorted(m.items()))
def install():
 b=authority()
 b.seal()
 b.exact(b.CAND,'27081_EXPECTED_FULL_APP.sha256','exact source before delta')
 b.restore_live(b.CAND)
 for test in ['source','patches']:subprocess.run([sys.executable,'-S','test_27081_'+test+'.py','--live'],check=True)
 old=b.parse(R/'27081_EXPECTED_FULL_APP.sha256')
 delta=pin['changes']
 require(set(delta)<=set(old) and all(old[k]!=v for k,v in delta.items()),'edit scope')
 new=old|delta
 (R/'27082_EXPECTED_FULL_APP.sha256').write_text(manifest(new))
 (R/'27082_BASE_27081_FULL_APP.sha256').write_text(manifest(old))
 (R/'27082_PROTECTED_SOURCE.sha256').write_text(manifest({p:h for p,h in old.items() if p not in delta}))
 for key in ('CHANGED_RUNTIME_ALLOWLIST','MODIFIED_ORIGINAL_PATHS','ADDED_RUNTIME_PATHS','DELETED_RUNTIME_PATHS'):
  (R/('27082_'+key+'.txt')).write_text(''.join(k+'\n' for k in sorted(delta)) if key.startswith(('CHANGED','MODIFIED')) else '')
 (R/'27082_AUTHORITY_AND_SCOPE.json').write_bytes((R/'27082_inputs.json').read_bytes())
 subprocess.run(['git','init','-q'],cwd=b.CAND,check=True)
 for n in (7,12,40):
  for tag,version in [('forward','27082'),('rollback','27081')]:
   data=gzip.decompress((R/('27082_'+tag+'.patch.gz')).read_bytes())
   patch(b.CAND,data,n)
   b.exact(b.CAND,version+'_EXPECTED_FULL_APP.sha256',tag+' '+str(n))
 patch(b.CAND,gzip.decompress((R/'27082_forward.patch.gz').read_bytes()),40)
 b.exact(b.CAND,'27082_EXPECTED_FULL_APP.sha256','frozen 27082')
 b.restore_live(b.CAND)
 b.exact(R,'27082_EXPECTED_FULL_APP.sha256','installed 27082')
 for name in pin['inherit']:
  text=(R/name).read_text().replace('27081','27082')
  if name.endswith(('.json','.sha256','.txt')):text=(R/name).read_text()
  if name in ('compile_27081_all.py','compile_27081_shaders.sh'):text=text.replace('== 425','== 427').replace('425/425','427/427')
  (R/name.replace('27081','27082')).write_text(text)
 source=(R/'test_27081_source.py').read_text().replace('build_27081_incremental','build_27082_incremental').replace('27081_EXPECTED_FULL_APP','27082_EXPECTED_FULL_APP')
 source=source.replace('assert all(base[p]==expected[p] for p in paths),name',"""assert all(((b.BASE/p).read_text().replace('(Iris27008JpegFdNative.isJpegRNative(outputFile.absolutePath) && isJpegR(outputFile))','Iris27008JpegFdNative.isJpegRNative(outputFile.absolutePath)')==(R/p).read_text() if name=='Jpeg444ExportEncoder.kt' else base[p]==expected[p]) for p in paths),name""")
 source=source.replace('def stripDiagnosticGain27076(text):', '''def stripDiagnosticGain27076(text):
 import hashlib
 path=next(p for p in expected if p.endswith('/GpuReferenceGainmapProducer.kt'))
 assert hashlib.sha256(text.encode()).hexdigest()==expected[path]
 prior=(R/'handoff_payload_27081'/path).read_text()
 for key in ('PHOTO_TONE_27003_FRAGMENT_SHADER','RAW_LUMA_RESIDUAL_FRAGMENT_SHADER','VERTEX_SHADER'):
  def body(x):return x.split('val '+key+' = """',1)[1].split('"""',1)[0]
  assert body(text)==body(prior),key
 assert 'fun direct82(' in text and 'class Finish82(' in text and 'glDispatchCompute' in text
 # Historical diagnostic normalization applies to the sealed predecessor only.
 text=prior''').replace('unchanged gain-map generator','unchanged original tone and gain shaders')
 (R/'test_27082_source.py').write_text(source)
 code=(R/'build_27081_incremental.py').read_text().split('def regress():',1)[1].replace('27081','27082').replace('27082_BASE_27063','27082_BASE_27081').replace('27063 APK bytes','27081 APK bytes').replace('2507 protected, 43 modified, 10 added, 211 deleted',f'{len(old)-len(delta)} protected, {len(delta)} modified, 0 added, 0 deleted').replace('27082 425/425','27082 427/427')
 (R/'build_27082_incremental.py').write_text((R/'27082_header.txt').read_text()+'\ndef regress():'+code)
 subprocess.run([sys.executable,'-S','verify_27082_v6_current_glsl.py','--inventory'],check=True)
 require(sha(R/'27082_V6_CURRENT_SHADER_INVENTORY.json')==pin['inventory'],'shader inventory')
 require(sha(R/"27082_REUSED_EXECUTABLES.json")==sha(R/"27081_REUSED_EXECUTABLES.json"),"original Git blob pins")
 names=[n.replace('27081','27082') for n in pin['inherit']]+['build_27082_incremental.py','test_27082_source.py','27082_V6_CURRENT_SHADER_INVENTORY.json','27082_EXPECTED_FULL_APP.sha256']
 (R/'27082_materialized.sha256').write_text(manifest({n:sha(R/n) for n in names}))
 shutil.copy2(R/'27082_inputs.json',R/'photon_27082_outputs/27082_inputs.json')
if __name__=='__main__':globals()[sys.argv[1].replace('-','_')]()
