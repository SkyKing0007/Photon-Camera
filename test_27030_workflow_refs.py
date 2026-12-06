from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27029_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27028|27029',lambda m:str(int(m[0])+1),old).replace('15952094507','15961246812').replace('highlight recovery and diagnostics','auxiliary fusion and durable diagnostics').replace('highlight diagnostic handoff','auxiliary diagnostic handoff').replace('C OFF Photo highlight recovery and diagnostic archive','C OFF Photo auxiliary capture/fusion and durable diagnostics').replace('2729 protected','2729 protected').replace('photon-27030-highlight-diagnostics','photon-27030-auxiliary-diagnostics')
assert (R/'.github/workflows/build-27030-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27030.txt')==1
assert 'ART_ID=15961246812' in (R/'build_27030_incremental.py').read_text()
print('PASS exact successful 27029 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
