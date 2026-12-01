from pathlib import Path
import re
R=Path(__file__).resolve().parent
def expected():
 old=(R/'27012_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
 marker='      - name: Fetch ONLY actual successful 27011 Actions artifact 15457861867\n'
 a,b=old.split(marker)
 prefix=a.replace(a.splitlines()[0],'name: Photon 27013 - Histogram-adaptive natural rendering',1).replace('      - TRIGGER_27012.txt','      - TRIGGER_27013.txt',1)
 step='      - name: Seal exact 27013 histogram-adaptive tonal handoff\n        run: |\n          python3 -S build_27013_incremental.py seal\n          python3 -S test_27013_source.py --payload\n          python3 -S test_27013_patches.py --payload\n          python3 -S test_27013_sealed_negatives.py\n          python3 -S test_27013_workflow_refs.py\n'
 tail=re.sub(r'27011|27012|0\.9727012',lambda m:{'27011':'27012','27012':'27013','0.9727012':'0.9727013'}[m[0]],marker+b).replace('15457861867','15513738395').replace('photon-27013-natural-tonal-rendering','photon-27013-histogram-adaptive-natural').replace('natural shadow and midtone source','histogram-adaptive FP16 reference tone source')
 return prefix+step+tail
if __name__=='__main__':
 e=expected();assert (R/'.github/workflows/build-27013-change-aware.yml').read_text()==e
 assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27013.txt')==1 and 'ART_ID=15513738395' in (R/'build_27013_incremental.py').read_text()
 assert 'apt-get' not in e and '--egl-preflight' not in e and 'host27013/' not in e
 print('PASS exact successful 27012 workflow history, same real compiler/cache/assembly/publication, zero new runner dependencies')
