from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27042_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27041|27042',lambda m:str(int(m[0])+1),old).replace('16133526195','16137229591').replace('2735 protected','2737 protected').replace('scene-referred HDR highlight gradation','natural highlight transition and HDR gain').replace('photon-27043-highlight-gradation','photon-27043-natural-highlight-transition')
assert (R/'.github/workflows/build-27043-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27043.txt')==1
assert 'ART_ID=16137229591' in (R/'build_27043_incremental.py').read_text()
print('PASS exact successful 27042 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
