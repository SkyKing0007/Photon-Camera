from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27025_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27024|27025',lambda m:str(int(m[0])+1),old).replace('15861574526','15911384312').replace('Adaptive RAW burst noise calibration','Adaptive RAW noise and support-aware reconstruction').replace('photon-27026-adaptive-noise-calibration','photon-27026-adaptive-noise-reconstruction')
assert (R/'.github/workflows/build-27026-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27026.txt')==1
assert 'ART_ID=15911384312' in (R/'build_27026_incremental.py').read_text()
print('PASS exact successful 27025 V3 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
