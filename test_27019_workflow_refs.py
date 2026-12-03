from pathlib import Path
import re,hashlib
R=Path(__file__).resolve().parent
def expected():
 old=(R/'27018_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
 assert hashlib.sha256(old.encode()).hexdigest()=='810258058240024dd0f5bccb2ea660a7dc1e96a4124d89bd3bd617b7c7256539'
 return re.sub(r'27017|27018',lambda m:str(int(m[0])+1),old).replace('15654335914','15667243904').replace('2717 protected','2708 protected').replace('Photon 27019 - Sabre chroma reconstruction','Photon 27019 - Continuous Sabre Resolve and sensor tuning').replace('photon-27019-sabre-chroma','photon-27019-sabre-sensor').replace('C OFF Photo chroma source','C OFF Photo Sabre source').replace('Seal exact 27019 chroma handoff','Seal exact 27019 Sabre handoff').replace('0.9727018-27019','0.9727019-27019')
if __name__=='__main__':
 e=expected();assert (R/'.github/workflows/build-27019-change-aware.yml').read_text()==e
 assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27019.txt')==1 and 'ART_ID=15667243904' in (R/'build_27019_incremental.py').read_text()
 assert 'test_27018_latest_preflight.py' not in e and 'apt-get' not in e
 print('PASS exact successful 27018 workflow derivative; one assembly and one publication')
