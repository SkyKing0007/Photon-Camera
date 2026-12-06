from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27031_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27030|27031',lambda m:str(int(m[0])+1),old).replace('15966866720','15970555156').replace('clipped-reference fusion and lightweight diagnostics','capture-only highlights and compact diagnostics').replace('2730 protected','2723 protected').replace('photon-27032-clipped-reference-diagnostics','photon-27032-v2-capture-highlight-diagnostics')
assert (R/'.github/workflows/build-27032-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27032.txt')==1
assert 'ART_ID=15970555156' in (R/'build_27032_incremental.py').read_text()
print('PASS exact successful 27031 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
