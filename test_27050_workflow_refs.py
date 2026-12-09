from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27049_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27048|27049',lambda m:str(int(m[0])+1),old)
e=e.replace('16320770125','16325299074').replace('smooth scene-calibrated HDR gain map','failure-only HDR focus recovery').replace('photon-27050-smooth-hdr-gain','photon-27050-focus-recovery').replace('2743 protected','2742 protected')
assert (R/'.github/workflows/build-27050-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27050.txt')==1
assert 'ART_ID=16325299074' in (R/'build_27050_incremental.py').read_text()
print('PASS exact successful 27049 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
