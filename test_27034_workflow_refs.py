from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27033_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27032|27033',lambda m:str(int(m[0])+1),old).replace('15997723529','16015116375').replace('2732 protected','2728 protected').replace('yellow chroma, SHORT mask and diagnostic retry','warm color, SHORT response and adaptive HDR').replace('photon-27034-yellow-short-diagnostics','photon-27034-warm-short-adaptive-hdr').replace('27034 color and mask handoff','27034 warm color and HDR handoff')
assert (R/'.github/workflows/build-27034-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27034.txt')==1
assert 'ART_ID=16015116375' in (R/'build_27034_incremental.py').read_text()
print('PASS exact successful 27033 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
