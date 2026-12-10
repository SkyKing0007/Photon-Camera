from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27050_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27049|27050',lambda m:str(int(m[0])+1),old)
e=e.replace('16325299074','16332803544').replace('failure-only HDR focus recovery','local Sabre variance-aware denoising').replace('photon-27051-focus-recovery','photon-27051-sabre-local-variance').replace('2742 protected','2740 protected')
assert (R/'.github/workflows/build-27051-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27051.txt')==1
assert 'ART_ID=16332803544' in (R/'build_27051_incremental.py').read_text()
print('PASS exact successful 27050 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
