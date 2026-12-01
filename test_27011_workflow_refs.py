from pathlib import Path
import re
R=Path(__file__).resolve().parent
def expected():
 old=(R/'27010_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
 marker='      - name: Fetch ONLY actual successful 27009 Actions artifact 15424990167\n'
 a,b=old.split(marker)
 prefix=a.replace(a.splitlines()[0],'name: Photon 27011 - Shadow latitude and high precision SDR',1).replace('      - TRIGGER_27010.txt','      - TRIGGER_27011.txt',1)
 step='      - name: Seal exact 27011 shadow latitude handoff\n        run: |\n          python3 -S build_27011_incremental.py seal\n          python3 -S test_27011_source.py --payload\n          python3 -S test_27011_patches.py --payload\n          python3 -S test_27011_sealed_negatives.py\n          python3 -S test_27011_workflow_refs.py\n'
 tail=re.sub(r'27009|27010',lambda m:{'27009':'27010','27010':'27011'}[m[0]],marker+b).replace('15424990167','15434503500').replace('2709 protected','2713 protected').replace('photon-27011-adaptive-natural-motiontrace','photon-27011-shadow-latitude').replace('continuous adaptive rendering and MotionTrace source','high precision SDR and shadow latitude source').replace('0.9727010-27011','0.9727011-27011')
 return prefix+step+tail
if __name__=='__main__':
 e=expected();assert (R/'.github/workflows/build-27011-change-aware.yml').read_text()==e
 assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27011.txt')==1 and 'ART_ID=15434503500' in (R/'build_27011_incremental.py').read_text()
 assert 'apt-get' not in e and '--egl-preflight' not in e and 'host27011/' not in e
 print('PASS exact successful 27010 workflow history, same real compiler/cache/assembly/publication, zero new runner dependencies')
