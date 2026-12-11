from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27056_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'2705[56]',lambda m:{'27055':'27056','27056':'27057'}[m[0]],old)
e=e.replace('16470585779','16486827482').replace('2746 protected','2754 protected').replace('HDR fusion and denoise settings','native SHORT CFA and Bento fusion').replace('photon-27057-hdr-fusion-denoise','photon-27057-native-short-bento')
assert (R/'.github/workflows/build-27057-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27057.txt')==1
assert 'ART_ID=16486827482' in (R/'build_27057_incremental.py').read_text()
print('PASS exact successful 27056 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
