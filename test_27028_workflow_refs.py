from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27027_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27026|27027',lambda m:str(int(m[0])+1),old).replace('15917416066','15941949838').replace('LK-R reconstruction and adaptive Photo finishing','SDR subject rendering and diagnostics').replace('27028 LK-R handoff','27028 SDR diagnostic handoff').replace('27028 C ON LK-R and C OFF Photo finishing','27028 C OFF Photo SDR and diagnostic archive').replace('2704 protected','2723 protected').replace('photon-27028-lkr-reconstruction','photon-27028-sdr-diagnostics').replace('0.9727027-27028','0.9727028-27028')
assert (R/'.github/workflows/build-27028-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27028.txt')==1
assert 'ART_ID=15941949838' in (R/'build_27028_incremental.py').read_text()
print('PASS exact successful 27027 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
