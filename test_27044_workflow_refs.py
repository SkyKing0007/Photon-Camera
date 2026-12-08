from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27043_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27042|27043',lambda m:str(int(m[0])+1),old).replace('16137229591','16170819453').replace('2737 protected','2735 protected').replace('natural highlight transition and HDR gain','coherent RAW highlight fusion and HDR gradation').replace('photon-27044-natural-highlight-transition','photon-27044-coherent-raw-highlight-fusion')
assert (R/'.github/workflows/build-27044-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27044.txt')==1
assert 'ART_ID=16170819453' in (R/'build_27044_incremental.py').read_text()
print('PASS exact successful 27043 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
