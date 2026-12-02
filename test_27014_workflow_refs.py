from pathlib import Path
import re
R=Path(__file__).resolve().parent
def expected():
 old=(R/'27013_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
 marker='      - name: Fetch ONLY actual successful 27012 Actions artifact 15513738395\n'
 a,b=old.split(marker)
 prefix=a.replace(a.splitlines()[0],'name: Photon 27014 - Shadow color latitude',1).replace('      - TRIGGER_27013.txt','      - TRIGGER_27014.txt',1)
 step='      - name: Seal exact 27014 shadow color latitude handoff\n        run: |\n          python3 -S build_27014_incremental.py seal\n          python3 -S test_27014_source.py --payload\n          python3 -S test_27014_patches.py --payload\n          python3 -S test_27014_sealed_negatives.py\n          python3 -S test_27014_workflow_refs.py\n'
 tail=re.sub(r'27012|27013|0\.9727013',lambda m:{'27012':'27013','27013':'27014','0.9727013':'0.9727014'}[m[0]],marker+b).replace('15513738395','15538398236').replace('photon-27014-histogram-adaptive-natural','photon-27014-shadow-color-latitude').replace('histogram-adaptive FP16 reference tone source','Sabre shadow color and FP16 reference chroma source')
 return prefix+step+tail
if __name__=='__main__':
 e=expected();assert (R/'.github/workflows/build-27014-change-aware.yml').read_text()==e
 assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27014.txt')==1 and 'ART_ID=15538398236' in (R/'build_27014_incremental.py').read_text()
 assert 'apt-get' not in e and '--egl-preflight' not in e and 'host27014/' not in e
 print('PASS exact successful 27013 workflow history, same real compiler/cache/assembly/publication, zero new runner dependencies')
