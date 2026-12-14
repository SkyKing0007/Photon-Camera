from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27063_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27062|27063',lambda m:{'27062':'27063','27063':'27068'}[m[0]],old)
e=e.replace('16639319019','16681908436').replace('0.9727063-27068','0.9727068-27068').replace('2751 protected','2749 protected').replace('Private ZSL RAW ownership and OEM HAL WB','Photo RAW exposure authority validation').replace('photon-27068-zsl-wb','photon-27068-raw-exposure-validation')
assert (R/'.github/workflows/build-27068-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27068.txt')==1
assert 'ART_ID=16681908436' in (R/'build_27068_incremental.py').read_text()
print('PASS exact successful 27063 workflow derivative; same compiler/cache/assembly/publication mechanics')
