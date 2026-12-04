from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27022_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27021|27022',lambda m:str(int(m[0])+1),old).replace('15807487710','15812301293').replace('2719 protected','2718 protected').replace('Adaptive auxiliary fusion reliability','Intelligent RAW fusion and precision correction').replace('photon-27023-adaptive-aux-reliability','photon-27023-raw-fusion-precision')
assert (R/'.github/workflows/build-27023-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27023.txt')==1
assert 'ART_ID=15812301293' in (R/'build_27023_incremental.py').read_text()
print('PASS exact successful 27022 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
