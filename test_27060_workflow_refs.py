from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27059_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'2705[89]',lambda m:{'27058':'27059','27059':'27060'}[m[0]],old)
e=e.replace('16569105819','16597535961').replace('2755 protected','2751 protected').replace('motion quarantine, AWB request consistency and GPU resource ownership','ArkCam-inspired independent SHORT/LONG ownership and terminal clipping').replace('photon-27060-motion-awb-gpu','photon-27060-hdr-ownership').replace('0.9727059-27060','0.9727060-27060')
assert (R/'.github/workflows/build-27060-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27060.txt')==1
assert 'ART_ID=16597535961' in (R/'build_27060_incremental.py').read_text()
print('PASS exact successful 27059 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
