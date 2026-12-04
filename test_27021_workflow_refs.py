from pathlib import Path
import re,hashlib
R=Path(__file__).resolve().parent
old=(R/'27020_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
assert hashlib.sha256(old.encode()).hexdigest()=='d57a5d31ca85856ddebd6eed3fd8ce1e0aa4e34da2918d53648859c73764334a'
e=re.sub(r'27019|27020',lambda m:str(int(m[0])+1),old).replace('15739918774','15787316393').replace('2711 protected','2715 protected').replace('Adaptive RAW HDR Sabre fusion','Role-specific auxiliary RAW fusion').replace('photon-27021-adaptive-raw-hdr','photon-27021-role-specific-aux').replace('0.9727020-27021','0.9727021-27021')
assert (R/'.github/workflows/build-27021-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27021.txt')==1
assert 'ART_ID=15787316393' in (R/'build_27021_incremental.py').read_text()
print('PASS exact successful 27020 workflow derivative; unchanged compiler/cache/assembly/publication mechanics')
