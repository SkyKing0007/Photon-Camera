#!/usr/bin/env python3
import hashlib,pathlib,shutil,subprocess,sys,tempfile,os
R=pathlib.Path(__file__).resolve().parent
entries={p:h for h,p in (x.split('  ',1) for x in (R/'27008_HANDOFF_HASHES.sha256').read_text().splitlines())}
# isolated replay does not need the remote repository's inherited inputs; verify those independently at Actions entry.
env=dict(os.environ);env.pop('GITHUB_ACTIONS',None)
with tempfile.TemporaryDirectory(prefix='27008-neg-') as d:
 t=pathlib.Path(d)
 for p in [*entries,'27008_HANDOFF_HASHES.sha256']:
  f=t/p;f.parent.mkdir(parents=True,exist_ok=True);shutil.copyfile(R/p,f)
 run=lambda:subprocess.run([sys.executable,'-S',str(t/'build_27008_incremental.py'),'seal'],capture_output=True,text=True,env=env)
 assert run().returncode==0
 cases=0
 for p in ['TRIGGER_27008.txt','.github/workflows/build-27008-change-aware.yml','27008_FORWARD_FULLINDEX.patch','27008_PROTECTED_SOURCE.sha256','compile_27008_shaders.sh','compile_27008_tone.py','27008_REUSED_EXECUTABLES.json','build_27008_incremental.py','host27008/gles/gleshost.c','test_27008_host.py','handoff_payload_27008/'+(R/'27008_CHANGED_RUNTIME_ALLOWLIST.txt').read_text().splitlines()[0]]:
  f=t/p;original=f.read_bytes();f.write_bytes(original+b'\n# tampered\n');assert run().returncode!=0,p;f.write_bytes(original);cases+=1
  f.unlink();assert run().returncode!=0,p;f.write_bytes(original);cases+=1
 extra=t/'handoff_payload_27008/app/unexpected.txt';extra.write_text('negative extra');assert run().returncode!=0;extra.unlink();cases+=1
 # Truncated/altered workflow with deliberately re-signed seal must still fail exact workflow derivation.
 p='.github/workflows/build-27008-change-aware.yml';f=t/p;original=f.read_bytes();f.write_bytes(original.replace(b'./gradlew --no-daemon --build-cache :app:assembleDebug',b'echo bypass',1));seal=t/'27008_HANDOFF_HASHES.sha256';originalseal=seal.read_text();seal.write_text(originalseal.replace(entries[p],hashlib.sha256(f.read_bytes()).hexdigest()));assert run().returncode!=0;f.write_bytes(original);seal.write_text(originalseal);cases+=1
 assert run().returncode==0
 print(f'PASS {cases} real missing/tamper/resealed-workflow/extra cases and restored clean seal')
