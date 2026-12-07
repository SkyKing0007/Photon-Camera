from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27036_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27035|27036',lambda m:str(int(m[0])+1),old).replace('16031421593','16091321992').replace('2727 protected','2728 protected').replace('unified auxiliary scene rendering','GPU exposure fusion and replay').replace('photon-27037-unified-auxiliary-scene','photon-27037-gpu-exposure-replay')
assert (R/'.github/workflows/build-27037-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27037.txt')==1
assert 'ART_ID=16091321992' in (R/'build_27037_incremental.py').read_text()
print('PASS exact successful 27036 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
