#!/usr/bin/env python3
"""27023 guarded successor to successful 27022. Adaptive RAW HDR auxiliary capture and noise-weighted Sabre fusion trial; real compiler gates retained."""
import argparse,gzip,hashlib,io,json,os,pathlib,re,shutil,subprocess,sys,tarfile,urllib.request,zipfile
R=pathlib.Path(__file__).resolve().parent
SHADER_COUNT=352 # exact current 27023 physical required shader inventory; not skip
TMP=R/'.photon_27023_work';OUT=R/'photon_27023_outputs'
ART=TMP/'27022-success.zip';BASE=TMP/'authority_27022';CAND=TMP/'candidate_27023'
REPO='SkyKing0007/Photon-Camera';BRANCH='experimental-clean-photon-rebuild'
RUN=47272084224;COMMIT='baf7e48af89f562408c5e151f132351241eda0af';ART_ID=15812301293
ART_SHA='0fce321c095d9c7b111fa60ed51d3eb1964f63b77e031a49e87d9ada9a7bbbfd'
TAR_SHA='686c259310ac2153911cde4544e7b4f80f32f185098d52676c3a5a7cd51e6d0d'
BUILDER_SHA='b52d9ce18bbf3117008d6aef26d889c6120ac32f3093c0141bf13dc5240106e5'
WORKFLOW_SHA='8a1183d6e2d4cb8259b29c3863955d793da6b3d44ca33904f869d71de2f91c00'
PRIOR_APK_SHA='ecb06107ec9d4c622f2f154df2fb37f15af7ab49cff60694c4aff39ac66d1a57'
PRIOR_APK_NAME='IrisCamera-0.9727022-27022-iris-rawr-debug.apk'
APKNAME='IrisCamera-0.9727023-27023-iris-rawr-debug.apk'
NBASE=2726;NFILES=2728;NCHANGE=10;NADDED=2;NMODIFIED=8;NDELETED=0;NPROTECTED=2718
NATIVE_SHA={'lib/arm64-v8a/liblkrpipeline.so': '037a5f62649dcac7034c789c8e7ea2f250ca818d1c1c364e09a59f6897530105', 'lib/arm64-v8a/libsrpipeline.so': 'f87cc70ad12a69345392a4eb73b6ec33739577ce8c39b7a4916180c344f67069', 'lib/armeabi-v7a/liblkrpipeline.so': '9297eb7c58ca242986bced32bf773dcc8d16c3beaa33c26142b152c585957b03', 'lib/armeabi-v7a/libsrpipeline.so': '48788035080e66efa63b693e35f0587d2f02e851b818c367f3915b6154b47d68'}
DONOR_SHA={
 'lib/arm64-v8a/libiris26972c129.so':'a70ba1b1e4e8c856b07c828bef4141d0097d19013a49f77c1f59e41ee0a52cae',
 'lib/arm64-v8a/libi72.so':'ab0698a4a7006564e22447402468a9e1ca349a9017180bc7767c4feec58e0331',
}
FILES=['27022_SUCCESSFUL_EXECUTED_BUILDER_REFERENCE.py', '27022_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml', '27023_ADDED_RUNTIME_PATHS.txt', '27023_AUTHORITY_AND_SCOPE.json', '27023_BASE_27022_FULL_APP.sha256', '27023_CHANGED_RUNTIME_ALLOWLIST.txt', '27023_COMMIT_MESSAGE.txt', '27023_DELETED_RUNTIME_PATHS.txt', '27023_EXPANDED_SHADER.sha256', '27023_EXPECTED_FULL_APP.sha256', '27023_FORWARD_FULLINDEX.patch', '27023_INFRASTRUCTURE_DIFF.txt', '27023_LEGACY_NATIVE.sha256', '27023_LOCAL_VERIFICATION.log', '27023_MODIFIED_ORIGINAL_PATHS.txt', '27023_NATIVE_SHADER_INVENTORY.json', '27023_PROTECTED_SOURCE.sha256', '27023_REUSED_EXECUTABLES.json', '27023_ROLLBACK_FULLINDEX.patch', '27023_SHADER_KOTLIN_FILES.txt', '27023_SHADER_OBJECTS.txt', '27023_STAGE_1_UPLOAD_PATHS.txt', '27023_STAGE_2_UPLOAD_PATHS.txt', '27023_STAGE_3_UPLOAD_PATHS.txt', '27023_V6_CURRENT_SHADER_INVENTORY.json', 'Emit27023.kt', 'README_PHOTON_27023.md', 'TRIGGER_27023.txt', 'build_27023_incremental.py', 'compile_27023_all.py', 'compile_27023_expanded.py', 'compile_27023_gainmap.py', 'compile_27023_probe.py', 'compile_27023_shaders.sh', 'compile_27023_shadow_expanded.py', 'compile_27023_tone.py', 'emit_27023_additions.py', 'expand_27023_adobe.py', 'host27023/AdmissionTest.kt', 'host27023/Emit.kt', 'host27023/Iris27020CAuxiliaryPolicyTest.java', 'host27023/Iris27020RendezvousTest.java', 'host27023/Parse.kt', 'host27023/ParseJava.java', 'host27023/aux_gl.log', 'host27023/current/27023-gpu.log', 'host27023/current/EmitAllAux.kt', 'host27023/current/TestCalibration.kt', 'host27023/current/calibration-kotlin.log', 'host27023/current/expanded/alignmentEvidence.frag', 'host27023/current/expanded/alignmentEvidence27023.frag', 'host27023/current/expanded/combine.frag', 'host27023/current/expanded/corroborate.frag', 'host27023/current/expanded/corroborate27023.frag', 'host27023/current/expanded/coverageReduction27023.frag', 'host27023/current/expanded/dualScene.frag', 'host27023/current/expanded/encodeRange.frag', 'host27023/current/expanded/evidenceProbe.frag', 'host27023/current/expanded/finalEvidence27021.frag', 'host27023/current/expanded/finishHdr.frag', 'host27023/current/expanded/gather.frag', 'host27023/current/expanded/normal.frag', 'host27023/current/expanded/patchMoments.frag', 'host27023/current/expanded/shortLayer27023.frag', 'host27023/current/full-emit.log', 'host27023/current/gles_harness.py', 'host27023/current/integration-current.log', 'host27023/current/late.frag', 'host27023/current/pack.frag', 'host27023/current/parse-current.log', 'host27023/current/pgtm.log', 'host27023/current/pgtm_cell_samples.comp', 'host27023/current/precision-rerun.log', 'host27023/current/sabre_gl.py', 'host27023/current/shadow-gpu.log', 'host27023/current/short-legacy-gpu.log', 'host27023/current/sidecar.frag', 'host27023/current/test_27023_gpu.py', 'host27023/current/test_aux_gl.py', 'host27023/current/test_integration_gl.py', 'host27023/current/test_pgtm.py', 'host27023/current/test_precision.py', 'host27023/current/test_shadow_gl27021.py', 'host27023/current/test_short_gl27022.py', 'host27023/current/unpack.frag', 'host27023/expanded/alignmentEvidence.frag', 'host27023/expanded/combine.frag', 'host27023/expanded/corroborate.frag', 'host27023/expanded/dualScene.frag', 'host27023/expanded/encodeRange.frag', 'host27023/expanded/evidenceProbe.frag', 'host27023/expanded/finalEvidence27021.frag', 'host27023/expanded/finishHdr.frag', 'host27023/expanded/gather.frag', 'host27023/expanded/normal.frag', 'host27023/gles_harness.py', 'host27023/integration_gl.log', 'host27023/sabre_gl.py', 'host27023/shadow_gl.log', 'host27023/short_gl27022.log', 'host27023/test_aux_gl.py', 'host27023/test_integration_gl.py', 'host27023/test_shadow_gl27021.py', 'host27023/test_short_gl27022.py', 'test_27023_aux_host.py', 'test_27023_chroma_host.py', 'test_27023_latest_preflight.py', 'test_27023_patches.py', 'test_27023_sealed_negatives.py', 'test_27023_sensor_host.py', 'test_27023_source.py', 'test_27023_texture_host.py', 'test_27023_tone_host.py', 'test_27023_workflow_refs.py', 'verify_27023_native_glsl.py', 'verify_27023_v6_current_glsl.py']
ALLOWED_MODIFIED=['app/src/main/java/com/hinnka/mycamera/processor/experimentc/Iris26975CPinnedDonorProEngine.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/processor/Iris26998GlesMgcRawSpatialStacker.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/processor/Iris27020SabreAuxiliaryShaders.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/processor/MultiFrameStacker.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw/DngPhotonProfileGainTableAlgorithm.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw/RawDemosaicProcessor.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw/RawLinearUintToFloatPass.kt', 'app/version.properties']
ALLOWED_ADDED=['app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/processor/Iris27023RawCalibration.kt', 'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw/Iris27023AuxiliaryLateResolve.kt']

def fail(msg):raise RuntimeError('27023 BLOCKED: '+str(msg))
def sha(path):
 h=hashlib.sha256()
 with open(path,'rb') as f:
  for b in iter(lambda:f.read(4*1024*1024),b''):h.update(b)
 return h.hexdigest()
def parse(path):
 d={}
 for line in path.read_text().splitlines():
  try:h,p=line.split('  ',1)
  except ValueError:fail('bad manifest '+str(path))
  if not re.fullmatch('[0-9a-f]{64}',h) or not p.startswith('app/') or '..' in pathlib.PurePosixPath(p).parts or p in d:fail('malformed/duplicate manifest '+p)
  d[p]=h
 return d
def scan(root):
 src=root/'app/src';required=[root/'app/build.gradle',root/'app/version.properties']
 if not src.is_dir() or not all(x.is_file() for x in required):fail('missing complete app/source/Gradle '+str(root))
 d={}
 for p in [*src.rglob('*'),*required]:
  if p.is_symlink():fail('source symlink '+str(p))
  if p.is_file():d[p.relative_to(root).as_posix()]=sha(p)
 return d
def exact(root,file,label):
 want=parse(R/file);got=scan(root)
 if got!=want:fail(label+f' missing={sorted(set(want)-set(got))[:8]} extra={sorted(set(got)-set(want))[:8]} mismatched={[p for p in want.keys()&got.keys() if want[p]!=got[p]][:8]}')
 print('PASS '+label+f': {len(got)} physical files')
 return got

def scope():
 a=parse(R/'27023_BASE_27022_FULL_APP.sha256');b=parse(R/'27023_EXPECTED_FULL_APP.sha256')
 changed=set((R/'27023_CHANGED_RUNTIME_ALLOWLIST.txt').read_text().splitlines())
 added=set((R/'27023_ADDED_RUNTIME_PATHS.txt').read_text().splitlines())
 modified=set((R/'27023_MODIFIED_ORIGINAL_PATHS.txt').read_text().splitlines())
 deleted=set((R/'27023_DELETED_RUNTIME_PATHS.txt').read_text().splitlines())
 if (len(a),len(b),len(changed),len(added),len(modified),len(deleted))!=(NBASE,NFILES,NCHANGE,NADDED,NMODIFIED,NDELETED):fail('count/protected source regression')
 if changed!=added|modified or added&set(a) or modified-set(a) or set(b)!=(set(a)|added) or deleted:fail('unexpected runtime change/deletion')
 if {p for p in set(a)&set(b) if a[p]!=b[p]}!=modified:fail('original source edits outside allowlist')
 protected={p:h for p,h in a.items() if p not in changed}
 if len(protected)!=NPROTECTED or protected!=parse(R/'27023_PROTECTED_SOURCE.sha256'):fail('protected source failed')
 if sha(R/'27022_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml')!=WORKFLOW_SHA or sha(R/'27022_SUCCESSFUL_EXECUTED_BUILDER_REFERENCE.py')!=BUILDER_SHA:fail('27022 actual executed reference changed')
 if (R/'handoff_payload_27023/app/version.properties').read_text()!='VERSION_MAJOR=0\nVERSION_MINOR=9726440\nVERSION_NAME=0.9727023\nVERSION_BUILD=27023\n':fail('27023 version not exact')
 allowed_modified=set(json.loads((R/'27023_AUTHORITY_AND_SCOPE.json').read_text())['allowed_modified_exact'])
 if allowed_modified!=modified:fail('changed original paths not explicit')
 if modified!=set(ALLOWED_MODIFIED) or added!=set(ALLOWED_ADDED):fail('new scope not exact')
 legacy=parse(R/'27023_LEGACY_NATIVE.sha256')
 if len(legacy)!=6 or any(a.get(p)!=h for p,h in legacy.items()) or any(b.get(p)!=h for p,h in legacy.items() if p not in modified):fail('exact predecessor C native source authority mismatch')
 if any(p not in ALLOWED_MODIFIED+ALLOWED_ADDED for p in changed):fail('runtime processing/source isolation violated')
 return changed,a,b

def seal():
 changed,a,b=scope();wf='.github/workflows/build-27023-change-aware.yml';trigger='TRIGGER_27023.txt'
 expect=set(FILES)|{wf,trigger}|{'handoff_payload_27023/'+p for p in changed}
 sealed={}
 for line in (R/'27023_HANDOFF_HASHES.sha256').read_text().splitlines():
  try:h,p=line.split('  ',1)
  except ValueError:fail('bad handoff hash seal')
  if p in sealed or not (R/p).is_file() or sha(R/p)!=h:fail('missing/tampered handoff file '+p)
  sealed[p]=h
 if set(sealed)!=expect:fail('missing/extra handoff file set '+str(sorted(set(sealed)^expect)[:10]))
 stages=[(R/f'27023_STAGE_{i}_UPLOAD_PATHS.txt').read_text().splitlines() for i in (1,2,3)]
 if stages[0]!=sorted((expect|{'27023_HANDOFF_HASHES.sha256'})-{wf,trigger}) or stages[1]!=[wf] or stages[2]!=[trigger]:fail('three upload stages not strict')
 payload=R/'handoff_payload_27023'
 if {p.relative_to(payload).as_posix() for p in payload.rglob('*') if p.is_file()}!=changed:fail('payload missing/extra')
 for p in changed:
  if sha(payload/p)!=b[p]:fail('source input tampering '+p)
 if sha(R/'.github/workflows/build-27023-change-aware.yml')!=sealed[wf]:fail('workflow after seal changed')
 subprocess.run([sys.executable,'-S','test_27023_workflow_refs.py'],cwd=R,check=True)
 if os.getenv('GITHUB_ACTIONS')=='true':
  from compile_27023_all import verify_reused,verify_compiler_transform
  verify_reused();verify_compiler_transform(R/'compile_26989_shaders.sh')
 print(f'PASS 27023 three-stage SHA seal, {NPROTECTED} protected, {NCHANGE} source delta')

def fetch():
 seal();token=os.getenv('GITHUB_TOKEN','')
 if not token or os.getenv('GITHUB_REPOSITORY')!=REPO or os.getenv('GITHUB_REF_NAME')!=BRANCH:fail('Actions credentials/target branch unavailable')
 def get(endpoint):
  req=urllib.request.Request('https://api.github.com/repos/'+REPO+'/'+endpoint,headers={'Authorization':'Bearer '+token,'Accept':'application/vnd.github+json'})
  with urllib.request.urlopen(req,timeout=120) as resp:return json.load(resp)
 run=get('actions/runs/'+str(RUN));art=get('actions/artifacts/'+str(ART_ID))
 if run.get('id')!=RUN or run.get('conclusion')!='success' or run.get('head_sha')!=COMMIT or run.get('head_branch')!=BRANCH:fail('27022 Actions run not successful/exact')
 if art.get('id')!=ART_ID or art.get('expired') or art.get('digest')!='sha256:'+ART_SHA or art.get('workflow_run',{}).get('id') not in (RUN,None):fail('27022 artifact identity/published digest')
 TMP.mkdir(parents=True,exist_ok=True)
 subprocess.run(['curl','--fail','--location','--retry','3','--silent','--show-error','-H','Authorization: Bearer '+token,'-H','Accept: application/vnd.github+json',f'https://api.github.com/repos/{REPO}/actions/artifacts/{ART_ID}/zip','-o',str(ART)],check=True)
 if sha(ART)!=ART_SHA:fail('downloaded successful 27022 ZIP mismatch')
 print('PASS exact successful 27022 Actions artifact fetched')

def prior_zip():
 if not ART.is_file() or sha(ART)!=ART_SHA:fail('successful 27022 ZIP inaccessible or wrong hash')
 return zipfile.ZipFile(ART)
def safe_extract_tar(data,dest):
 with tarfile.open(fileobj=io.BytesIO(data),mode='r:gz') as t:
  for m in t:
   path=pathlib.PurePosixPath(m.name)
   if not m.isfile() or not path.parts or path.parts[0]!='app' or path.is_absolute() or '..' in path.parts or m.issym() or m.islnk():fail('unsafe 27022 compiled TAR entry '+m.name)
  t.extractall(dest,filter='data')

def recover():
 seal()
 for folder in (BASE,CAND):
  if folder.exists():shutil.rmtree(folder)
 BASE.mkdir(parents=True)
 with prior_zip() as z:
  if z.testzip():fail('27022 ZIP CRC invalid')
  def get(name):
   p='photon_27022_outputs/'+name
   if p not in z.namelist():fail('27022 successful compiled receipt missing '+p)
   return z.read(p)
  src=get('27022_candidate_app_source.tar.gz')
  if hashlib.sha256(src).hexdigest()!=TAR_SHA or get('27022_candidate_app_source.tar.gz.sha256')!=f'{TAR_SHA}  27022_candidate_app_source.tar.gz\n'.encode():fail('27022 actual compiled TAR mismatch')
  if get('27022_EXPECTED_FULL_APP.sha256')!=(R/'27023_BASE_27022_FULL_APP.sha256').read_bytes() or get('27022_PREBUILD_SEALED_APP.sha256')!=(R/'27023_BASE_27022_FULL_APP.sha256').read_bytes():fail('compiled source manifest authority differs')
  if hashlib.sha256(get('ACTUAL_EXECUTED_build_27022_incremental.py')).hexdigest()!=BUILDER_SHA or BUILDER_SHA not in get('27022_ACTUAL_EXECUTED_BUILDER.sha256').decode():fail('successful executed builder not pinned')
  if hashlib.sha256(get('ACTUAL_EXECUTED_build-27022-change-aware.yml')).hexdigest()!=WORKFLOW_SHA or WORKFLOW_SHA not in get('27022_ACTUAL_EXECUTED_WORKFLOW.sha256').decode():fail('successful executed workflow not pinned')
  if PRIOR_APK_NAME not in z.namelist() or PRIOR_APK_SHA not in get('27022_APK.sha256').decode() or hashlib.sha256(z.read(PRIOR_APK_NAME)).hexdigest()!=PRIOR_APK_SHA:fail('successful 27022 APK identity')
  identity=get('27022_ACTIONS_IDENTITY.txt').decode()
  if 'git_sha='+COMMIT not in identity or 'github_run_id='+str(RUN) not in identity:fail('27022 Actions job identity')
  compiler=get('27022_COMPILER_STATUS.txt').decode()
  for phrase in ('REAL PINNED GLSL COMPILE: PASS','REAL SPIR-V VALIDATION/OPTIMIZATION: PASS','REAL KOTLIN COMPILE: PASS','REAL JAVA COMPILE: PASS','REAL TWO-ABI NDK/CMake COMPILE: PASS','REAL ANDROID Gradle :app:assembleDebug: PASS','RUNTIME SOURCE INVARIANCE: PASS'):
   if phrase not in compiler:fail('27022 compiler proof absent: '+phrase)
  for task in (':app:compileDebugKotlin',':app:compileDebugJavaWithJavac',':app:configureCMakeDebug[arm64-v8a]',':app:buildCMakeDebug[arm64-v8a]',':app:configureCMakeDebug[armeabi-v7a]',':app:buildCMakeDebug[armeabi-v7a]',':app:assembleDebug','BUILD SUCCESSFUL'):
   if 'PASS '+task not in get('27022_REAL_GRADLE_TASKS.txt').decode():fail('27022 predecessor Gradle task absent: '+task)
  safe_extract_tar(src,BASE)
 exact(BASE,'27023_BASE_27022_FULL_APP.sha256','actual successful 27022 compiled source')
 shutil.copytree(BASE,CAND)
 changed,_,b=scope()
 for p in sorted(changed):
  dest=CAND/p;dest.parent.mkdir(parents=True,exist_ok=True);shutil.copyfile(R/'handoff_payload_27023'/p,dest)
 exact(CAND,'27023_EXPECTED_FULL_APP.sha256','exact 27023 isolated candidate')
 print('PASS actual 27022 compiled authority and isolated 27023 candidate recovered')

def restore_live(root):
 if not (R/'gradlew').is_file() or not (R/'app/build.gradle').is_file():fail('live checkout missing real Gradle')
 if (R/'app/src').exists():shutil.rmtree(R/'app/src')
 shutil.copytree(root/'app/src',R/'app/src')
 shutil.copyfile(root/'app/version.properties',R/'app/version.properties')
 shutil.copyfile(root/'app/build.gradle',R/'app/build.gradle')
 if (R/'app/.cxx').exists():shutil.rmtree(R/'app/.cxx')

def prepare_base():
 # Single latest compiled runtime authority. No previous source reconstruction.
 recover();restore_live(BASE)
 exact(R,'27023_BASE_27022_FULL_APP.sha256','actual 27022 live predecessor restored')
 subprocess.run([sys.executable,'-S','test_27023_latest_preflight.py'],cwd=R,check=True)
 OUT.mkdir(parents=True,exist_ok=True)
 changed,_,_=scope()
 (OUT/'27023_SOURCE_SCOPE.txt').write_text(f'27022 Actions={RUN} commit={COMMIT} artifact={ART_ID} artifact_zip_sha={ART_SHA} actual_compiled_source_tar_sha={TAR_SHA}\nactual_runner_sha={BUILDER_SHA} actual_workflow_sha={WORKFLOW_SHA} prior_apk_sha={PRIOR_APK_SHA}\nbase={NBASE} candidate={NFILES} changes={NCHANGE} modified={NMODIFIED} added={NADDED} protected={NPROTECTED} deleted={NDELETED}\n'+''.join(p+'\n' for p in sorted(changed)))
 print('PASS latest-only 27022 authority, verified successful predecessor receipts; no recursive replay')

def install():
 seal();exact(BASE,'27023_BASE_27022_FULL_APP.sha256','27022 baseline before install')
 exact(CAND,'27023_EXPECTED_FULL_APP.sha256','27023 frozen candidate before install')
 old=OUT/'27022_SUCCESSFUL_REAL_GLSL_SPIRV_COMPILER.txt'
 # Historical 26904 checks have been run; require predecessor successful Actions compiler receipt too.
 with prior_zip() as z:
  source=z.read('photon_27022_outputs/27022_REAL_GLSL_SPIRV_COMPILER.txt').decode()
  if 'PASS actual 26974 24/24 C GLES' not in source or 'PASS inherited historical 24/24 and actual current 349/349 26989 donor/Iris C shader compilation' not in source:fail('27022 real pinned GLSL/SPIR-V receipt missing')
 (OUT/'27022_SUCCESSFUL_REAL_GLSL_SPIRV_COMPILER.txt').write_text(source)
 with prior_zip() as z:
  con=z.read('photon_27022_outputs/27022_CON_REAL_GLSL_SPIRV_COMPILER.txt').decode()
  if 'PASS 26989 C ON 14/14 static shader stages real GLSL/SPIR-V opt/val' not in con:fail('27022 real C ON shader proof absent')
 (OUT/'27022_SUCCESSFUL_CON_REAL_GLSL_SPIRV_COMPILER.txt').write_text(con)
 with prior_zip() as z:
  native=z.read('photon_27022_outputs/27022_NATIVE_REAL_GLSL_SPIRV_COMPILER.txt').decode()
  if 'PASS 61/61 private Vulkan variants real compile/opt/val' not in native:fail('27022 real native shader proof absent')
 (OUT/'27022_SUCCESSFUL_NATIVE_REAL_GLSL_SPIRV_COMPILER.txt').write_text(native)
 with prior_zip() as z:
  for name, phrase in (('27022_EXPANDED_REAL_GLSL_SPIRV.txt','PASS 27022 exact expanded donor shader GLSL/SPIR-V compile/opt/val and pair link'),('27022_SHADOW_REAL_GLSL_SPIRV.txt','PASS 27022 expanded RAW adjustment pair original/310 GLSL and SPIR-V opt/val'),('27022_GAINMAP_REAL_GLSL_SPIRV.txt','PASS 27022 actual HDR gainmap pair original/310 GLSL and SPIR-V opt/val'),('27022_TONE_REAL_GLSL_SPIRV.txt','PASS 27022 actual GPU SDR tone pair original/310 GLSL and SPIR-V opt/val')):
   receipt=z.read('photon_27022_outputs/'+name).decode()
   if phrase not in receipt:fail('27022 predecessor expanded shader proof missing '+name)
   (OUT/('27022_SUCCESSFUL_'+name.removeprefix('27022_'))).write_text(receipt)
 shutil.rmtree(R/'app/src');shutil.copytree(CAND/'app/src',R/'app/src')
 shutil.copyfile(CAND/'app/version.properties',R/'app/version.properties')
 shutil.copyfile(CAND/'app/build.gradle',R/'app/build.gradle')
 exact(R,'27023_EXPECTED_FULL_APP.sha256','live installed 27023 SHA source')
 print('PASS installed exact 27023 C OFF Photo Sabre chroma source; production unapproved')

def regress():
 seal();exact(R,'27023_EXPECTED_FULL_APP.sha256','27023 live protected runtime')
 subprocess.run([sys.executable,'-S','test_27023_source.py','--live'],cwd=R,check=True)
 subprocess.run([sys.executable,'-S','test_27023_tone_host.py'],cwd=R,check=True)
 subprocess.run([sys.executable,'-S','test_27023_chroma_host.py'],cwd=R,check=True)
 subprocess.run([sys.executable,'-S','test_27023_sensor_host.py'],cwd=R,check=True)
 subprocess.run([sys.executable,'-S','test_27023_aux_host.py'],cwd=R,check=True)
 subprocess.run([sys.executable,'-S','test_27023_texture_host.py'],cwd=R,check=True)
 subprocess.run([sys.executable,'-S','compile_27023_probe.py','--audit'],cwd=R,check=True)
 subprocess.run([sys.executable,'-S','verify_27023_v6_current_glsl.py','--audit'],cwd=R,check=True)
 subprocess.run([sys.executable,'-S','verify_27023_native_glsl.py','--audit'],cwd=R,check=True)
 exact(R,'27023_EXPECTED_FULL_APP.sha256','27023 live after host tests')
 (OUT/'27023_HOST_TEST_SOURCE_SEAL.txt').write_text(sha(R/'27023_EXPECTED_FULL_APP.sha256')+'\n')

def verified_regress():
 seal();exact(R,'27023_EXPECTED_FULL_APP.sha256','27023 live protected runtime')
 if (OUT/'27023_HOST_TEST_SOURCE_SEAL.txt').read_text()!=sha(R/'27023_EXPECTED_FULL_APP.sha256')+'\n':fail('current host execution receipt missing')
 subprocess.run([sys.executable,'-S','test_27023_source.py','--live'],cwd=R,check=True)

def stage_native():
 seal()
 with prior_zip() as z:
  with zipfile.ZipFile(io.BytesIO(z.read(PRIOR_APK_NAME))) as apk:
   if apk.testzip():fail('27022 published APK CRC')
   for p,want in NATIVE_SHA.items():
    data=apk.read(p)
    if hashlib.sha256(data).hexdigest()!=want:fail('successful native ABI hash regression '+p)
    dest=R/'app/build/verified_rawlens26931/jniLibs'/p.removeprefix('lib/')
    dest.parent.mkdir(parents=True,exist_ok=True);dest.write_bytes(data)
    if sha(dest)!=want:fail('staged native binary differs '+p)
 print('PASS exact successful 27022 dual ABI RawLens native binaries')

def verify_compiled():
 verified_regress();from compile_27023_all import verify_receipts
 verify_receipts();success=OUT/'27022_SUCCESSFUL_REAL_GLSL_SPIRV_COMPILER.txt'
 current=OUT/'27023_REAL_GLSL_SPIRV_COMPILER.txt'
 if 'PASS 26989 C ON 14/14 static shader stages real GLSL/SPIR-V opt/val' not in (OUT/'27022_SUCCESSFUL_CON_REAL_GLSL_SPIRV_COMPILER.txt').read_text():fail('27022 predecessor C ON shader receipt missing')
 if not success.is_file() or 'PASS actual 26974 24/24 C GLES' not in success.read_text() or 'PASS inherited historical 24/24 and actual current 349/349 26989 donor/Iris C shader compilation' not in success.read_text():fail('27022 actual successful shader proof missing')
 if not current.is_file() or 'PASS actual 26974 24/24 C GLES' not in current.read_text() or 'PASS inherited historical 24/24 and actual current {SHADER_COUNT}/{SHADER_COUNT} 26989 donor/Iris C shader compilation'.format(SHADER_COUNT=SHADER_COUNT) not in current.read_text():fail('current Actions 24/24 + 27023 352/352 shader recompilation proof missing')
 con=OUT/'27023_CON_REAL_GLSL_SPIRV_COMPILER.txt'
 if not con.is_file() or 'PASS 26989 C ON 14/14 static shader stages real GLSL/SPIR-V opt/val' not in con.read_text():fail('new C ON real shader compiler proof missing')
 v6=OUT/'27023_V6_CURRENT_STATIC_GLSL_SPIRV_COMPILER.txt'
 if not v6.is_file() or f'PASS 26989 physical current {SHADER_COUNT}/{SHADER_COUNT} static donor/Iris C ESSL GLSL + SPIR-V opt/val' not in v6.read_text():fail('current C shader parser and SPIR-V optimizer must actually pass')
 for p,want in NATIVE_SHA.items():
  if sha(R/'app/build/verified_rawlens26931/jniLibs'/p.removeprefix('lib/'))!=want:fail('staged dual ABI LKR mismatch')
 for p,want in DONOR_SHA.items():
  if sha(R/'app/src/main/jniLibs'/p.removeprefix('lib/'))!=want:fail('original pinned donor sidecar mismatch')
 OUT.mkdir(exist_ok=True)
 (OUT/'27023_PREBUILD_SEALED_APP.sha256').write_bytes((R/'27023_EXPECTED_FULL_APP.sha256').read_bytes())
 if 'PASS 61/61 private Vulkan variants real compile/opt/val' not in (OUT/'27023_NATIVE_REAL_GLSL_SPIRV_COMPILER.txt').read_text():fail('missing actual private Vulkan compiler proof')
 if 'PASS 27023 expanded RAW adjustment pair original/310 GLSL and SPIR-V opt/val' not in (OUT/'27023_SHADOW_REAL_GLSL_SPIRV.txt').read_text():fail('missing new expanded shadow shader proof')
 if 'PASS exact 26989 runtime ESSL300 OES preview pair compile/link' not in (OUT/'27023_PREVIEW_REAL_GLSL.txt').read_text():fail('current real preview shader compile/link missing')
 if 'PASS exact 27023 runtime ESSL300 OES zoom probe compile/link' not in (OUT/'27023_C_PROBE_REAL_GLSL.txt').read_text():fail('new actual OES zoom probe compiler proof absent')
 print('PASS prebuild source seal + current actual pinned SPIR-V/GLSL + dual ABI native input')

def finalize():
 verified_regress();from compile_27023_all import verify_receipts
 verify_receipts()
 if (OUT/'27023_PREBUILD_SEALED_APP.sha256').read_bytes()!=(R/'27023_EXPECTED_FULL_APP.sha256').read_bytes():fail('prebuild SHA seal absent')
 log=(OUT/'27023_gradle_assemble.log').read_text(errors='replace')
 tasks=(':app:compileDebugKotlin',':app:compileDebugJavaWithJavac',':app:configureCMakeDebug[arm64-v8a]',':app:buildCMakeDebug[arm64-v8a]',':app:configureCMakeDebug[armeabi-v7a]',':app:buildCMakeDebug[armeabi-v7a]',':app:assembleDebug','BUILD SUCCESSFUL')
 for task in tasks:
  if task not in log:fail('not proven actual Gradle task '+task)
 subprocess.run([sys.executable,'-S','verify_26906_native_cache.py','postflight'],cwd=R,check=True)
 apks=list((R/'app/build/outputs/apk').rglob('*.apk'))
 if len(apks)!=1:fail('exactly one newly assembled Android APK required')
 shutil.copy2(apks[0],R/APKNAME)
 if (R/APKNAME).stat().st_size<1_000_000:fail('suspicious APK size')
 with zipfile.ZipFile(R/APKNAME) as apk:
  if apk.testzip() or not {'AndroidManifest.xml','classes.dex'}<=set(apk.namelist()):fail('invalid Android output APK archive')
  for p,want in {**NATIVE_SHA,**DONOR_SHA}.items():
   if hashlib.sha256(apk.read(p)).hexdigest()!=want:fail('assembled APK native binary hash mismatch '+p)
  if not any(x.startswith('lib/arm64-v8a/libiris26972c.so') for x in apk.namelist()):fail('original C native library not linked')
  for abi in ('arm64-v8a','armeabi-v7a'):
   for lib in ('libiris26983conlkr.so','libiris26983conjpeg.so','libiris26985clkr2420.so','libiris27008cjpeg.so'):
    if f'lib/{abi}/{lib}' not in apk.namelist():fail('C ON native link missing '+abi+'/'+lib)
   import tempfile
   with tempfile.TemporaryDirectory() as td:
    so=pathlib.Path(td)/'private.so';so.write_bytes(apk.read(f'lib/{abi}/libiris26985clkr2420.so'))
    deps=subprocess.check_output(['readelf','-d',str(so)],text=True)
    if any(lib in deps for lib in ('liblkrpipeline.so','libsrpipeline.so','libneuralnetworks.so')):fail('C native isolation failure '+abi)
    syms=subprocess.check_output(['readelf','-Ws',str(so)],text=True)
    if any('Java_com_hinnka_mycamera_processor_Iris26985CLkrNative_'+m not in syms for m in ('nativeMerge','nativeSetDenoise','nativeFree','nativeSetNoiseModel','nativeRecordRawNoise')):fail('private JNI missing '+abi)
    export=pathlib.Path(td)/'export.so';export.write_bytes(apk.read(f'lib/{abi}/libiris27008cjpeg.so'))
    syms=subprocess.check_output(['readelf','-Ws',str(export)],text=True)
    for method in ('writeNative','writeJpegRNative','isJpegRNative'):
     if 'Java_com_hinnka_mycamera_processor_experimentc_original129_gallery_Iris27008JpegFdNative_'+method not in syms:fail('direct export JNI missing '+abi+'/'+method)
    interop=pathlib.Path(td)/'interop.so';interop.write_bytes(apk.read(f'lib/{abi}/libiris26983conlkr.so'))
    syms=subprocess.check_output(['readelf','-Ws',str(interop)],text=True)
    for method in ('nativePrepare','nativePublishRgba16f','nativePublishClipR16f'):
     if 'Java_com_hinnka_mycamera_processor_GlesIris26983COnLkrBridge_'+method not in syms:fail('C private interop JNI missing '+abi+'/'+method)
 exact(R,'27023_EXPECTED_FULL_APP.sha256','actual assembled 27023 source unchanged')
 OUT.mkdir(exist_ok=True)
 (OUT/'27023_COMPILER_STATUS.txt').write_text('REAL PINNED GLSL COMPILE: PASS\nREAL SPIR-V VALIDATION/OPTIMIZATION: PASS\nREAL KOTLIN COMPILE: PASS\nREAL JAVA COMPILE: PASS\nREAL TWO-ABI NDK/CMake COMPILE: PASS\nREAL ANDROID Gradle :app:assembleDebug: PASS\nRUNTIME SOURCE INVARIANCE: PASS (2718 protected, 8 modified, 2 added)\nEXPERIMENT C CONTROLLED DEVICE TRIAL: ENABLED\nEXPERIMENT C PRODUCTION READY: NO\nDEVICE IQ VALIDATION: NOT RUN\n')
 (OUT/'27023_REAL_GRADLE_TASKS.txt').write_text(''.join('PASS '+p+'\n' for p in tasks))
 (OUT/'27023_APK.sha256').write_text(sha(R/APKNAME)+'  '+APKNAME+'\n')
 wf=R/'.github/workflows/build-27023-change-aware.yml'
 (OUT/'27023_ACTUAL_EXECUTED_BUILDER.sha256').write_text(sha(R/'build_27023_incremental.py')+'  build_27023_incremental.py\n')
 (OUT/'27023_ACTUAL_EXECUTED_WORKFLOW.sha256').write_text(sha(wf)+'  '+wf.relative_to(R).as_posix()+'\n')
 (OUT/'27023_ACTIONS_IDENTITY.txt').write_text('git_sha='+os.getenv('GITHUB_SHA','NOT_IN_ACTIONS')+'\ngithub_run_id='+os.getenv('GITHUB_RUN_ID','NOT_IN_ACTIONS')+'\n')
 for item in ('27023_BASE_27022_FULL_APP.sha256','27023_EXPECTED_FULL_APP.sha256','27023_PROTECTED_SOURCE.sha256','27023_CHANGED_RUNTIME_ALLOWLIST.txt','27023_ADDED_RUNTIME_PATHS.txt','27023_MODIFIED_ORIGINAL_PATHS.txt','27023_DELETED_RUNTIME_PATHS.txt','27023_AUTHORITY_AND_SCOPE.json'):
  shutil.copy2(R/item,OUT/item)
 shutil.copy2(R/'build_27023_incremental.py',OUT/'ACTUAL_EXECUTED_build_27023_incremental.py')
 shutil.copy2(wf,OUT/'ACTUAL_EXECUTED_build-27023-change-aware.yml')
 with (OUT/'27023_candidate_app_source.tar.gz').open('wb') as f:
  with gzip.GzipFile(filename='',mode='wb',compresslevel=1,mtime=0,fileobj=f) as gz:
   with tarfile.open(fileobj=gz,mode='w') as t:
    for rel in sorted(parse(R/'27023_EXPECTED_FULL_APP.sha256')):
     path=R/rel;m=t.gettarinfo(str(path),arcname=rel);m.uid=m.gid=0;m.uname=m.gname='';m.mtime=0
     with path.open('rb') as opened:t.addfile(m,opened)
 (OUT/'27023_candidate_app_source.tar.gz.sha256').write_text(sha(OUT/'27023_candidate_app_source.tar.gz')+'  27023_candidate_app_source.tar.gz\n')
 print('PASS real compiled 27023 source/APK SHA proof; IQ not proven until on-device')

if __name__=='__main__':
 try:
  parser=argparse.ArgumentParser();parser.add_argument('command',choices=('seal','fetch','prepare-base','install','regress','stage-native','verify-compiled','finalize'));args=parser.parse_args()
  globals()[args.command.replace('-','_')]()
 except Exception as e:print('27023 BUILD ERROR:',e,file=sys.stderr);sys.exit(1)
