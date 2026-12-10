from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27052_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27051|27052|9727051|9727052',lambda m:{"27051":"27052","27052":"27054","9727051":"9727052","9727052":"9727054"}[m[0]],old)
e=e.replace('16357667865','16365218584').replace('exact HDRNet PGTM upload optimization','Google LTM and shadow/color recovery').replace('photon-27054-pgtm-transfer','photon-27054-google-ltm').replace('2740 protected','2732 protected')
assert (R/'.github/workflows/build-27054-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27054.txt')==1
assert 'ART_ID=16365218584' in (R/'build_27054_incremental.py').read_text()
print('PASS exact successful 27052 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
