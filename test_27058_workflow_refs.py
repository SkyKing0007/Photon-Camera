from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27057_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'2705[67]',lambda m:{'27056':'27057','27057':'27058'}[m[0]],old)
e=e.replace('16486827482','16555685935').replace('2754 protected','2753 protected').replace('native SHORT CFA and Bento fusion','PGTM edge order, RAW dump and Pixel compatibility').replace('photon-27058-native-short-bento','photon-27058-pgtm-raw-pixel')
assert (R/'.github/workflows/build-27058-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27058.txt')==1
assert 'ART_ID=16555685935' in (R/'build_27058_incremental.py').read_text()
print('PASS exact successful 27057 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
