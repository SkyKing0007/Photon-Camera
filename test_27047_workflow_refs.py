from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27046_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27045|27046',lambda m:str(int(m[0])+1),old)
e=e.replace('16220028727','16228154924').replace('2737 protected','2731 protected').replace('coherent RAW replacement and scene-calibrated HDR','physical HDR fusion and highlight dezipper').replace('photon-27047-scene-calibrated-hdr','photon-27047-physical-hdr-v8')
assert (R/'.github/workflows/build-27047-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27047.txt')==1
assert 'ART_ID=16228154924' in (R/'build_27047_incremental.py').read_text()
print('PASS exact successful 27046 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
