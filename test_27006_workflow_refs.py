from pathlib import Path
import re
R=Path(__file__).resolve().parent
def expected():
 old=(R/'27005_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
 marker='      - name: Fetch ONLY actual successful 27004 Actions artifact 15288290120\n'
 a,b=old.split(marker)
 prefix=a.replace(a.splitlines()[0],'name: Photon 27006 - C OFF continuous live exposure',1).replace('      - TRIGGER_27005.txt','      - TRIGGER_27006.txt',1)
 step='      - name: Seal exact 27006 C OFF continuous exposure handoff\n        run: |\n          python3 -S build_27006_incremental.py seal\n          python3 -S test_27006_source.py --payload\n          python3 -S test_27006_patches.py --payload\n          python3 -S test_27006_sealed_negatives.py\n          python3 -S test_27006_workflow_refs.py\n'
 tail=re.sub(r'27004|27005',lambda m:{'27004':'27005','27005':'27006'}[m[0]],marker+b).replace('15288290120','15291884551').replace('2703 protected','2706 protected').replace('photon-27006-c-off-gpu-reference-rendering','photon-27006-c-off-continuous-exposure').replace('C OFF GPU reference rendering source','C OFF continuous exposure source')
 return prefix+step+tail
if __name__=='__main__':
 e=expected();assert (R/'.github/workflows/build-27006-change-aware.yml').read_text()==e
 assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27006.txt')==1 and 'ART_ID=15291884551' in (R/'build_27006_incremental.py').read_text()
 print('PASS exact successful 27005 workflow history plus new sealed checks; real compiler/cache/assembly and one publication gate retained')
