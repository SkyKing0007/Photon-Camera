from pathlib import Path
import re
R=Path(__file__).resolve().parent
def expected():
 old=(R/'27003_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
 marker='      - name: Fetch ONLY actual successful 27002 Actions artifact 15279278637\n'
 a,b=old.split(marker)
 prefix=a.replace(a.splitlines()[0],'name: Photon 27004 - C exposure stability and exact RAW recovery',1).replace('      - TRIGGER_27003.txt','      - TRIGGER_27004.txt',1)
 step='      - name: Seal exact 27004 C exposure stability and capture recovery handoff\n        run: |\n          python3 -S build_27004_incremental.py seal\n          python3 -S test_27004_source.py --payload\n          python3 -S test_27004_patches.py --payload\n          python3 -S test_27004_sealed_negatives.py\n          python3 -S test_27004_workflow_refs.py\n'
 tail=re.sub(r'27002|27003',lambda m:{'27002':'27003','27003':'27004'}[m[0]],marker+b).replace('15279278637','15285117549').replace('2693 protected','2704 protected').replace('0.9727003-27004','0.9727004-27004').replace('photon-27004-c-off-gpu-tone-recovery-contrast-zoom','photon-27004-c-exposure-stability-raw-recovery').replace('C OFF GPU tone, capture recovery, contrast and zoom source','C exposure stability and exact RAW recovery source')
 return prefix+step+tail
if __name__=='__main__':
 e=expected();assert (R/'.github/workflows/build-27004-change-aware.yml').read_text()==e
 assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27004.txt')==1 and 'ART_ID=15285117549' in (R/'build_27004_incremental.py').read_text()
 print('PASS exact successful 27003 workflow history plus new sealed checks; real compiler/cache/assembly and one publication gate retained')
