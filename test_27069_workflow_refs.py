from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27063_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27062|27063',lambda m:{'27062':'27063','27063':'27069'}[m[0]],old)
e=e.replace('16639319019','16681908436').replace('0.9727063-27069','0.9727069-27069').replace('2751 protected','2746 protected').replace('Private ZSL RAW ownership and OEM HAL WB','SHORT ownership and censor validation').replace('photon-27069-zsl-wb','photon-27069-short-ownership-validation')
assert (R/'.github/workflows/build-27069-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27069.txt')==1
assert 'ART_ID=16681908436' in (R/'build_27069_incremental.py').read_text()
print('PASS exact successful 27063 workflow derivative; same compiler/cache/assembly/publication mechanics')
