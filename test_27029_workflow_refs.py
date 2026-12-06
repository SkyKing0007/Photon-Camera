from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27028_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27027|27028',lambda m:str(int(m[0])+1),old).replace('15941949838','15952094507').replace('SDR subject rendering and diagnostics','highlight recovery and diagnostics').replace('SDR diagnostic handoff','highlight diagnostic handoff').replace('C OFF Photo SDR and diagnostic archive','C OFF Photo highlight recovery and diagnostic archive').replace('2723 protected','2729 protected').replace('photon-27029-sdr-diagnostics','photon-27029-highlight-diagnostics')
assert (R/'.github/workflows/build-27029-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27029.txt')==1
assert 'ART_ID=15952094507' in (R/'build_27029_incremental.py').read_text()
print('PASS exact successful 27028 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
