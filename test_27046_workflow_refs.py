from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27045_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27044|27045',lambda m:str(int(m[0])+1),old).replace('16189521609','16220028727').replace('2736 protected','2737 protected').replace('universal highlight recovery and HDR gradation','coherent RAW replacement and scene-calibrated HDR').replace('photon-27046-universal-highlight-recovery','photon-27046-scene-calibrated-hdr')
assert (R/'.github/workflows/build-27046-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27046.txt')==1
assert 'ART_ID=16220028727' in (R/'build_27046_incremental.py').read_text()
print('PASS exact successful 27045 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
