from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27035_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27034|27035',lambda m:str(int(m[0])+1),old).replace('16020656073','16031421593').replace('2720 protected','2727 protected').replace('scene-linear HDR and private LK-R','unified auxiliary scene rendering').replace('C OFF Photo HDR and private C ON LK-R','C OFF Photo unified auxiliary scene rendering').replace('photon-27036-scene-hdr-lkr','photon-27036-unified-auxiliary-scene')
assert (R/'.github/workflows/build-27036-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27036.txt')==1
assert 'ART_ID=16031421593' in (R/'build_27036_incremental.py').read_text()
print('PASS exact successful 27035 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
