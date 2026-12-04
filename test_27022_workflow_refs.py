from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27021_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27020|27021',lambda m:str(int(m[0])+1),old).replace('15787316393','15807487710').replace('2715 protected','2719 protected').replace('Role-specific auxiliary RAW fusion','Adaptive auxiliary fusion reliability').replace('photon-27022-role-specific-aux','photon-27022-adaptive-aux-reliability').replace('0.9727021-27022','0.9727022-27022')
assert (R/'.github/workflows/build-27022-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27022.txt')==1
assert 'ART_ID=15807487710' in (R/'build_27022_incremental.py').read_text()
print('PASS exact successful 27021 workflow derivative; unchanged compiler/cache/assembly/publication mechanics')
