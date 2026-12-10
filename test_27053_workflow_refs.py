from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27052_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27051|27052|9727051|9727052',lambda m:str(int(m[0])+1),old)
e=e.replace('16357667865','16365218584').replace('exact HDRNet PGTM upload optimization','deep-shadow tonal and color recovery').replace('photon-27053-pgtm-transfer','photon-27053-shadow-latitude').replace('2740 protected','2743 protected')
assert (R/'.github/workflows/build-27053-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27053.txt')==1
assert 'ART_ID=16365218584' in (R/'build_27053_incremental.py').read_text()
print('PASS exact successful 27052 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
