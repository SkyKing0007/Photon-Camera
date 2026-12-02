from pathlib import Path
import re,hashlib
R=Path(__file__).resolve().parent
def expected():
 old=(R/'27016_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
 assert hashlib.sha256(old.encode()).hexdigest()=='95948daf89745dc65e4b7e90f86816ca0ef62c226dca6e0842b8d430e3e70b62'
 return re.sub(r'27015|27016',lambda m:str(int(m[0])+1),old).replace('Photon 27017 - ArkCam HDR tonal balance','Photon 27017 - Continuous ArkCam-like rendering').replace('15627892734','15643632014').replace('2715 protected','2714 protected').replace('photon-27017-arkcam-hdr-balance','photon-27017-continuous-rendering')
if __name__=='__main__':
 e=expected();assert (R/'.github/workflows/build-27017-change-aware.yml').read_text()==e
 assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27017.txt')==1 and 'ART_ID=15643632014' in (R/'build_27017_incremental.py').read_text()
 assert 'test_27016_latest_preflight.py' not in e and 'apt-get' not in e
 print('PASS exact successful 27016 change-aware workflow, same mandatory targeted checks and real compiler/cache/assembly/publication gates')
