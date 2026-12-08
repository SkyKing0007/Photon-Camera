from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27044_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27044|27043',lambda m:str(int(m[0])+1),old).replace('16170819453','16189521609').replace('2735 protected','2736 protected').replace('coherent RAW highlight fusion and HDR gradation','universal highlight recovery and HDR gradation').replace('photon-27045-coherent-raw-highlight-fusion','photon-27045-universal-highlight-recovery')
assert (R/'.github/workflows/build-27045-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27045.txt')==1
assert 'ART_ID=16189521609' in (R/'build_27045_incremental.py').read_text()
print('PASS exact successful 27044 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
