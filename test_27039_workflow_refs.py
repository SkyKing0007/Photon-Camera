from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27038_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27037|27038',lambda m:str(int(m[0])+1),old).replace('16105702543','16111375820').replace('2732 protected','2736 protected').replace('highlight evidence and compact replay','texture accounting and failed capture diagnostics').replace('photon-27039-highlight-compact-replay','photon-27039-texture-failure-diagnostics').replace('9727038-27039','9727039-27039')
assert (R/'.github/workflows/build-27039-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27039.txt')==1
assert 'ART_ID=16111375820' in (R/'build_27039_incremental.py').read_text()
print('PASS exact successful 27038 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
