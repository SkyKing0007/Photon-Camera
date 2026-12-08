from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27040_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27039|27040',lambda m:str(int(m[0])+1),old).replace('16116197954','16129693164').replace('2728 protected','2731 protected').replace('9727040-27041','9727041-27041')
assert (R/'.github/workflows/build-27041-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27041.txt')==1
assert 'ART_ID=16129693164' in (R/'build_27041_incremental.py').read_text()
print('PASS exact successful 27040 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
