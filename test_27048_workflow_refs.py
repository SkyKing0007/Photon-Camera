from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27047_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27046|27047',lambda m:str(int(m[0])+1),old)
e=e.replace('16228154924','16316250574').replace('2731 protected','2743 protected').replace('physical HDR fusion and highlight dezipper','HDR capture ingress ordering fix').replace('photon-27048-physical-hdr-v8','photon-27048-hdr-ingress-order')
assert (R/'.github/workflows/build-27048-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27048.txt')==1
assert 'ART_ID=16316250574' in (R/'build_27048_incremental.py').read_text()
print('PASS exact successful 27047 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
