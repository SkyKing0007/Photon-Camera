from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27023_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27022|27023',lambda m:str(int(m[0])+1),old).replace('15812301293','15854717105').replace('2718 protected','2720 protected').replace('Intelligent RAW fusion and precision correction','Measured RAW support and chroma integrity').replace('photon-27024-raw-fusion-precision','photon-27024-chroma-integrity')
assert (R/'.github/workflows/build-27024-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27024.txt')==1
assert 'ART_ID=15854717105' in (R/'build_27024_incremental.py').read_text()
print('PASS exact successful 27023 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
