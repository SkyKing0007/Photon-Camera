from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27034_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27033|27034',lambda m:str(int(m[0])+1),old).replace('16015116375','16020656073').replace('2728 protected','2720 protected').replace('warm color, SHORT response and adaptive HDR','scene-linear HDR and private LK-R').replace('warm color and HDR handoff','scene-linear HDR and private LK-R handoff').replace('C OFF Photo warm color, SHORT response and adaptive HDR','C OFF Photo HDR and private C ON LK-R').replace('photon-27035-warm-short-adaptive-hdr','photon-27035-scene-hdr-lkr')
assert (R/'.github/workflows/build-27035-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27035.txt')==1
assert 'ART_ID=16020656073' in (R/'build_27035_incremental.py').read_text()
print('PASS exact successful 27034 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
