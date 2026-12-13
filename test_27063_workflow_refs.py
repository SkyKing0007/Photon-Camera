from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27062_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27061|27062',lambda m:{'27061':'27062','27062':'27063'}[m[0]],old)
e=e.replace('16632158556','16639319019').replace('0.9727062-27063','0.9727063-27063').replace('2747 protected','2751 protected').replace('Integrated ZSL, NORMAL continuity and adaptive HDR capture','Private ZSL RAW ownership and OEM HAL WB').replace('photon-27063-integrated-capture-hdr','photon-27063-zsl-wb')
assert (R/'.github/workflows/build-27063-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27063.txt')==1
assert 'ART_ID=16639319019' in (R/'build_27063_incremental.py').read_text()
print('PASS exact successful 27062 workflow derivative; same compiler/cache/assembly/publication mechanics')
