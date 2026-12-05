from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27026_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27025|27026',lambda m:str(int(m[0])+1),old).replace('15911384312','15917416066').replace('Adaptive RAW noise and support-aware reconstruction','LK-R reconstruction and adaptive Photo finishing').replace('photon-27027-adaptive-noise-reconstruction','photon-27027-lkr-reconstruction').replace('0.9727026-27027','0.9727027-27027').replace('27027 auxiliary RAW handoff','27027 LK-R handoff').replace('27027 C OFF Photo auxiliary RAW source','27027 C ON LK-R and C OFF Photo finishing').replace('2728 protected','2704 protected')
assert (R/'.github/workflows/build-27027-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27027.txt')==1
assert 'ART_ID=15917416066' in (R/'build_27027_incremental.py').read_text()
print('PASS exact successful 27026 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
