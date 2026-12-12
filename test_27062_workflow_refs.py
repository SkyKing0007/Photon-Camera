from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27061_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27060|27061',lambda m:{'27060':'27061','27061':'27062'}[m[0]],old)
e=e.replace('16626644640','16632158556').replace('photon-27062-live-zsl','photon-27062-integrated-capture-hdr').replace('0.9727061-27062','0.9727062-27062').replace('ArkCam-style shutter-time ZSL snapshot and live auxiliary acquisition','Integrated ZSL, NORMAL continuity and adaptive HDR capture')
assert (R/'.github/workflows/build-27062-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27062.txt')==1
assert 'ART_ID=16632158556' in (R/'build_27062_incremental.py').read_text()
print('PASS exact successful 27061 workflow derivative; same compiler/cache/assembly/publication mechanics')
