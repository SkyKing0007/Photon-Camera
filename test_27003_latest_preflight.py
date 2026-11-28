#!/usr/bin/env python3
"""Replay original 27002 tests only in exact isolated historical fixtures. Never build an old APK."""
import pathlib,subprocess,sys,tempfile,shutil,os
import build_27003_incremental as b
R=b.R

def run(t,*args):subprocess.run([sys.executable,'-S',*map(str,args)],cwd=t,check=True)

def historical(t,preflight=True):
 for p in R.iterdir():
  if p.is_file() and not p.is_symlink() and p.suffix!='.apk':shutil.copy2(p,t/p.name)
  elif p.is_dir() and (p.name in ('.github','26985_host_fixtures','26986_host_fixtures') or p.name in tuple('handoff_payload_'+str(n) for n in (26935,26975,26983,26989,26991,26992,26993,26994,26995,26996,26997,26998,26999,27000,27001,27002))):shutil.copytree(p,t/p.name)
 subprocess.run(['git','init','-q',str(t)],check=True)
 shutil.copytree(b.BASE/'app',t/'app')
 oldwork=t/'.photon_27002_work';oldwork.mkdir();shutil.copytree(b.BASE/'app',oldwork/'candidate_27002'/'app')
 patch=t/'27002_ROLLBACK_FULLINDEX.patch';cmd=['git','apply','--whitespace=nowarn'];subprocess.run(cmd+['--check',str(patch)],cwd=t,check=True);subprocess.run(cmd+[str(patch)],cwd=t,check=True)
 old=b.parse(R/'27002_BASE_27001_FULL_APP.sha256');assert b.scan(t)==old
 shutil.copytree(t/'app',oldwork/'authority_27001'/'app')
 if preflight:
  run(t,'test_27002_latest_preflight.py')
 # Original exact live 27002 regressions, including 26992/26991 processing, owner and Spektra.
 (t/'photon_27002_outputs').mkdir(exist_ok=True);shutil.rmtree(t/'app');shutil.copytree(b.BASE/'app',t/'app');run(t,'build_27002_incremental.py','regress')
 assert b.scan(t)==b.parse(R/'27003_BASE_27002_FULL_APP.sha256') and b.scan(oldwork/'authority_27001')==old

if __name__=='__main__':
 b.exact(b.BASE,'27003_BASE_27002_FULL_APP.sha256','actual latest 27002 authority');b.exact(R,'27003_BASE_27002_FULL_APP.sha256','actual 27002 live baseline');b.exact(b.CAND,'27003_EXPECTED_FULL_APP.sha256','frozen 27003 successor')
 with tempfile.TemporaryDirectory(prefix='27003-exact-27002-history-') as td:historical(pathlib.Path(td))
 b.exact(b.BASE,'27003_BASE_27002_FULL_APP.sha256','actual 27002 unchanged');b.exact(R,'27003_BASE_27002_FULL_APP.sha256','live baseline unchanged');b.exact(b.CAND,'27003_EXPECTED_FULL_APP.sha256','frozen successor unchanged')
 print('PASS original 27002 preflight and runtime regressions on exact historical inputs; no previous APK rebuild')
