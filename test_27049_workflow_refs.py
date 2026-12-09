from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27048_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27047|27048',lambda m:str(int(m[0])+1),old)
e=e.replace('16316250574','16320770125').replace('HDR capture ingress ordering fix','smooth scene-calibrated HDR gain map').replace('photon-27049-hdr-ingress-order','photon-27049-smooth-hdr-gain')
assert (R/'.github/workflows/build-27049-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27049.txt')==1
assert 'ART_ID=16320770125' in (R/'build_27049_incremental.py').read_text()
print('PASS exact successful 27048 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
