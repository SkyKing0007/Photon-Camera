from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27055_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'2705[45]',lambda m:{'27054':'27055','27055':'27056'}[m[0]],old)
e=e.replace('16463773730','16470585779').replace('2754 protected','2746 protected').replace('Google LTM asset loader and fixed ratio','HDR fusion and denoise settings').replace('photon-27056-google-ltm-asset-fix','photon-27056-hdr-fusion-denoise')
assert (R/'.github/workflows/build-27056-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27056.txt')==1
assert 'ART_ID=16470585779' in (R/'build_27056_incremental.py').read_text()
print('PASS exact successful 27055 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
