from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27024_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27023|27024',lambda m:str(int(m[0])+1),old).replace('15854717105','15861574526').replace('2720 protected','2728 protected').replace('Measured RAW support and chroma integrity','Adaptive RAW burst noise calibration').replace('photon-27025-chroma-integrity','photon-27025-adaptive-noise-calibration')
assert (R/'.github/workflows/build-27025-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27025.txt')==1
assert 'ART_ID=15861574526' in (R/'build_27025_incremental.py').read_text()
print('PASS exact successful 27024 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
