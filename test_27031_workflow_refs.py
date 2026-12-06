from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27030_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27029|27030',lambda m:str(int(m[0])+1),old).replace('15961246812','15966866720').replace('auxiliary fusion and durable diagnostics','clipped-reference fusion and lightweight diagnostics').replace('auxiliary diagnostic handoff','highlight diagnostic handoff').replace('C OFF Photo auxiliary capture/fusion and durable diagnostics','C OFF Photo clipped-reference fusion and lightweight diagnostics').replace('2729 protected','2730 protected').replace('photon-27031-auxiliary-diagnostics','photon-27031-clipped-reference-diagnostics')
assert (R/'.github/workflows/build-27031-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27031.txt')==1
assert 'ART_ID=15966866720' in (R/'build_27031_incremental.py').read_text()
print('PASS exact successful 27030 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
