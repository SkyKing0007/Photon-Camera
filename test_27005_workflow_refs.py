from pathlib import Path
import re
R=Path(__file__).resolve().parent
def expected():
 old=(R/'27004_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
 marker='      - name: Fetch ONLY actual successful 27003 Actions artifact 15285117549\n'
 a,b=old.split(marker)
 prefix=a.replace(a.splitlines()[0],'name: Photon 27005 - C OFF GPU reference rendering and saturation',1).replace('      - TRIGGER_27004.txt','      - TRIGGER_27005.txt',1)
 step='      - name: Seal exact 27005 C OFF GPU rendering handoff\n        run: |\n          python3 -S build_27005_incremental.py seal\n          python3 -S test_27005_source.py --payload\n          python3 -S test_27005_patches.py --payload\n          python3 -S test_27005_sealed_negatives.py\n          python3 -S test_27005_workflow_refs.py\n'
 tail=re.sub(r'27003|27004',lambda m:{'27003':'27004','27004':'27005'}[m[0]],marker+b).replace('15285117549','15288290120').replace('2704 protected','2703 protected').replace('0.9727004-27005','0.9727005-27005').replace('photon-27005-c-exposure-stability-raw-recovery','photon-27005-c-off-gpu-reference-rendering').replace('C exposure stability and exact RAW recovery source','C OFF GPU reference rendering source')
 return prefix+step+tail
if __name__=='__main__':
 e=expected();assert (R/'.github/workflows/build-27005-change-aware.yml').read_text()==e
 assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27005.txt')==1 and 'ART_ID=15288290120' in (R/'build_27005_incremental.py').read_text()
 print('PASS exact successful 27004 workflow history plus new sealed checks; real compiler/cache/assembly and one publication gate retained')
