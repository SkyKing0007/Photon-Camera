from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27060_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27059|27060',lambda m:{'27059':'27060','27060':'27061'}[m[0]],old)
e=e.replace('16597535961','16626644640').replace('2751 protected','2747 protected').replace('ArkCam-inspired independent SHORT/LONG ownership and terminal clipping','ArkCam-style shutter-time ZSL snapshot and live auxiliary acquisition').replace('photon-27061-hdr-ownership','photon-27061-live-zsl').replace('0.9727060-27061','0.9727061-27061')
assert (R/'.github/workflows/build-27061-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27061.txt')==1
assert 'ART_ID=16626644640' in (R/'build_27061_incremental.py').read_text()
print('PASS exact successful 27060 workflow derivative; same compiler/cache/assembly/publication mechanics')
