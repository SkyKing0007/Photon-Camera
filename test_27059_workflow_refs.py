from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27058_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'2705[78]',lambda m:{'27057':'27058','27058':'27059'}[m[0]],old)
e=e.replace('16555685935','16569105819').replace('2753 protected','2755 protected').replace('PGTM edge order, RAW dump and Pixel compatibility','motion quarantine, AWB request consistency and GPU resource ownership').replace('photon-27059-pgtm-raw-pixel','photon-27059-motion-awb-gpu').replace('0.9727058-27059','0.9727059-27059')
assert (R/'.github/workflows/build-27059-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27059.txt')==1
assert 'ART_ID=16569105819' in (R/'build_27059_incremental.py').read_text()
print('PASS exact successful 27058 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
