from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27032_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27031|27032',lambda m:str(int(m[0])+1),old).replace('15970555156','15997723529').replace('2723 protected','2732 protected').replace('capture-only highlights and compact diagnostics','yellow chroma, SHORT mask and diagnostic retry').replace('photon-27033-v2-capture-highlight-diagnostics','photon-27033-yellow-short-diagnostics').replace('27033 highlight diagnostic handoff','27033 color and mask handoff')
assert (R/'.github/workflows/build-27033-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27033.txt')==1
assert 'ART_ID=15997723529' in (R/'build_27033_incremental.py').read_text()
print('PASS exact successful 27032 workflow derivative; compiler/cache/assembly/publication mechanics unchanged')
