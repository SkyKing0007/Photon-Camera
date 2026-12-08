from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27041_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27040|27041',lambda m:str(int(m[0])+1),old).replace('16129693164','16133526195').replace('2731 protected','2735 protected').replace('9727041-27042','9727042-27042').replace('unified FULL HDR Sabre accumulation','scene-referred HDR highlight gradation').replace('photon-27042-unified-full-hdr','photon-27042-highlight-gradation')
assert (R/'.github/workflows/build-27042-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27042.txt')==1
assert 'ART_ID=16133526195' in (R/'build_27042_incremental.py').read_text()
print('PASS exact successful 27041 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
