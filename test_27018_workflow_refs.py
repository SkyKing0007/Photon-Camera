from pathlib import Path
import re,hashlib
R=Path(__file__).resolve().parent
def expected():
 old=(R/'27017_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
 assert hashlib.sha256(old.encode()).hexdigest()=='0c7799def8f03b7facfaf81b33ec70d9df66faba86cc0cdfaea1bd47b6bb045b'
 return re.sub(r'27016|27017',lambda m:str(int(m[0])+1),old).replace('Photon 27018 - Continuous ArkCam-like rendering','Photon 27018 - Sabre chroma reconstruction').replace('15643632014','15654335914').replace('2714 protected','2717 protected').replace('photon-27018-continuous-rendering','photon-27018-sabre-chroma').replace('C OFF Photo rendering source','C OFF Photo chroma source').replace('Seal exact 27018 rendering handoff','Seal exact 27018 chroma handoff')
if __name__=='__main__':
 e=expected();assert (R/'.github/workflows/build-27018-change-aware.yml').read_text()==e
 assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27018.txt')==1 and 'ART_ID=15654335914' in (R/'build_27018_incremental.py').read_text()
 assert 'test_27017_latest_preflight.py' not in e and 'apt-get' not in e
 print('PASS exact 27017 change-aware workflow with new version/scope; real compiler/cache/assembly/publication gates retained')
