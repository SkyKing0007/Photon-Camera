from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27054_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'9727054|9727052|27054|27052',lambda m:{"27054":"27055","27052":"27054","9727054":"9727055","9727052":"9727054"}[m[0]],old)
e=e.replace('16365218584','16463773730').replace('2732 protected','2754 protected').replace('Google LTM and shadow/color recovery','Google LTM asset loader and fixed ratio').replace('photon-27055-google-ltm','photon-27055-google-ltm-asset-fix')
assert (R/'.github/workflows/build-27055-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27055.txt')==1
assert 'ART_ID=16463773730' in (R/'build_27055_incremental.py').read_text()
print('PASS exact successful 27054 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
