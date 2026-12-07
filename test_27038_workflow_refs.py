from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27037_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27036|27037',lambda m:str(int(m[0])+1),old).replace('16091321992','16105702543').replace('2728 protected','2732 protected').replace('GPU exposure fusion and replay','highlight evidence and compact replay').replace('photon-27038-gpu-exposure-replay','photon-27038-highlight-compact-replay').replace('9727037-27038','9727038-27038')
assert (R/'.github/workflows/build-27038-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27038.txt')==1
assert 'ART_ID=16105702543' in (R/'build_27038_incremental.py').read_text()
print('PASS exact successful 27037 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
