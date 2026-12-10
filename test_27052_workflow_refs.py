from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27051_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27050|27051',lambda m:str(int(m[0])+1),old)
e=e.replace('16332803544','16357667865').replace('local Sabre variance-aware denoising','exact HDRNet PGTM upload optimization').replace('photon-27052-sabre-local-variance','photon-27052-pgtm-transfer').replace('0.9727051-27052','0.9727052-27052')
assert (R/'.github/workflows/build-27052-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27052.txt')==1
assert 'ART_ID=16357667865' in (R/'build_27052_incremental.py').read_text()
print('PASS exact successful 27051 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
