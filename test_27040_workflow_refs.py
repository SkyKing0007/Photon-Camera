from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27039_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27038|27039',lambda m:str(int(m[0])+1),old).replace('16111375820','16116197954').replace('2736 protected','2728 protected').replace('texture accounting and failed capture diagnostics','unified FULL HDR Sabre accumulation').replace('photon-27040-texture-failure-diagnostics','photon-27040-unified-full-hdr').replace('9727039-27040','9727040-27040')
assert (R/'.github/workflows/build-27040-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27040.txt')==1
assert 'ART_ID=16116197954' in (R/'build_27040_incremental.py').read_text()
print('PASS exact successful 27039 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
