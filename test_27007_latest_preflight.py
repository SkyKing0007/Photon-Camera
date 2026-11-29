#!/usr/bin/env python3
"""Replay original 27006 tests only in exact isolated historical fixtures. Never build an old APK."""
import pathlib,subprocess,sys,tempfile,shutil,os
import build_27007_incremental as b
R=b.R

def run(t,*args):subprocess.run([sys.executable,'-S',*map(str,args)],cwd=t,check=True)

def historical(t,preflight=True):
 for p in R.iterdir():
  if p.is_file() and not p.is_symlink() and p.suffix!='.apk':shutil.copy2(p,t/p.name)
  elif p.is_dir() and (p.name in ('.github','26985_host_fixtures','26986_host_fixtures') or p.name in tuple('handoff_payload_'+str(n) for n in (26935,26975,26983,26989,26991,26992,26993,26994,26995,26996,26997,26998,26999,27000,27001,27002,27003,27004,27005,27006))):shutil.copytree(p,t/p.name)
 subprocess.run(['git','init','-q',str(t)],check=True)
 shutil.copytree(b.BASE/'app',t/'app')
 oldwork=t/'.photon_27006_work';oldwork.mkdir();shutil.copytree(b.BASE/'app',oldwork/'candidate_27006'/'app')
 patch=t/'27006_ROLLBACK_FULLINDEX.patch';cmd=['git','apply','--whitespace=nowarn'];subprocess.run(cmd+['--check',str(patch)],cwd=t,check=True);subprocess.run(cmd+[str(patch)],cwd=t,check=True)
 old=b.parse(R/'27006_BASE_27005_FULL_APP.sha256');assert b.scan(t)==old
 shutil.copytree(t/'app',oldwork/'authority_27005'/'app')
 if preflight:
  run(t,'test_27006_latest_preflight.py')
 # Original exact live 27006 regressions, including 26992/26991 processing, owner and Spektra.
 (t/'photon_27006_outputs').mkdir(exist_ok=True);shutil.rmtree(t/'app');shutil.copytree(b.BASE/'app',t/'app');run(t,'build_27006_incremental.py','regress')
 assert b.scan(t)==b.parse(R/'27007_BASE_27006_FULL_APP.sha256') and b.scan(oldwork/'authority_27005')==old

if __name__=='__main__':
 b.exact(b.BASE,'27007_BASE_27006_FULL_APP.sha256','actual latest 27006 authority');b.exact(R,'27007_BASE_27006_FULL_APP.sha256','actual 27006 live baseline');b.exact(b.CAND,'27007_EXPECTED_FULL_APP.sha256','frozen 27007 successor')
 with tempfile.TemporaryDirectory(prefix='27007-exact-27006-history-') as td:historical(pathlib.Path(td))
 b.exact(b.BASE,'27007_BASE_27006_FULL_APP.sha256','actual 27006 unchanged');b.exact(R,'27007_BASE_27006_FULL_APP.sha256','live baseline unchanged');b.exact(b.CAND,'27007_EXPECTED_FULL_APP.sha256','frozen successor unchanged')
 print('PASS original 27006 preflight and runtime regressions on exact historical inputs; no previous APK rebuild')
