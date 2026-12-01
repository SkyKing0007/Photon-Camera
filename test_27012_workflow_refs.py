from pathlib import Path
import re
R=Path(__file__).resolve().parent
def expected():
 old=(R/'27011_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
 marker='      - name: Fetch ONLY actual successful 27010 Actions artifact 15434503500\n'
 a,b=old.split(marker)
 prefix=a.replace(a.splitlines()[0],'name: Photon 27012 - Natural shadows and adaptive tonal rendering',1).replace('      - TRIGGER_27011.txt','      - TRIGGER_27012.txt',1)
 step='      - name: Seal exact 27012 natural tonal handoff\n        run: |\n          python3 -S build_27012_incremental.py seal\n          python3 -S test_27012_source.py --payload\n          python3 -S test_27012_patches.py --payload\n          python3 -S test_27012_sealed_negatives.py\n          python3 -S test_27012_workflow_refs.py\n'
 tail=re.sub(r'27010|27011',lambda m:{'27010':'27011','27011':'27012'}[m[0]],marker+b).replace('15434503500','15457861867').replace('2713 protected','2716 protected').replace('photon-27012-shadow-latitude','photon-27012-natural-tonal-rendering').replace('high precision SDR and shadow latitude source','natural shadow and midtone source').replace('0.9727011-27012','0.9727012-27012')
 return prefix+step+tail
if __name__=='__main__':
 e=expected();assert (R/'.github/workflows/build-27012-change-aware.yml').read_text()==e
 assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27012.txt')==1 and 'ART_ID=15457861867' in (R/'build_27012_incremental.py').read_text()
 assert 'apt-get' not in e and '--egl-preflight' not in e and 'host27012/' not in e
 print('PASS exact successful 27011 workflow history, same real compiler/cache/assembly/publication, zero new runner dependencies')
