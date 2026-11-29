from pathlib import Path
import re
R=Path(__file__).resolve().parent
def expected():
 old=(R/'27006_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
 marker='      - name: Fetch ONLY actual successful 27005 Actions artifact 15291884551\n'
 a,b=old.split(marker)
 prefix=a.replace(a.splitlines()[0],'name: Photon 27007 - LK-R and adaptive Sabre sharpening',1).replace('      - TRIGGER_27006.txt','      - TRIGGER_27007.txt',1)
 step='      - name: Seal exact 27007 LK-R and adaptive sharpening handoff\n        run: |\n          python3 -S build_27007_incremental.py seal\n          python3 -S test_27007_source.py --payload\n          python3 -S test_27007_patches.py --payload\n          python3 -S test_27007_sealed_negatives.py\n          python3 -S test_27007_workflow_refs.py\n'
 tail=re.sub(r'27005|27006',lambda m:{'27005':'27006','27006':'27007'}[m[0]],marker+b).replace('15291884551','15297390520').replace('2706 protected','2688 protected').replace('photon-27007-c-off-continuous-exposure','photon-27007-lkr-sabre-sharpening').replace('C OFF continuous exposure source','LK-R and adaptive Sabre sharpening source')
 return prefix+step+tail
if __name__=='__main__':
 e=expected();assert (R/'.github/workflows/build-27007-change-aware.yml').read_text()==e
 assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27007.txt')==1 and 'ART_ID=15297390520' in (R/'build_27007_incremental.py').read_text()
 print('PASS exact successful 27006 workflow history plus new sealed checks; real compiler/cache/assembly and one publication gate retained')
