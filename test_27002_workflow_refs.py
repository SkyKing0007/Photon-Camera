from pathlib import Path
import re
R=Path(__file__).resolve().parent
def expected():
 old=(R/'27001_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
 marker='      - name: Fetch ONLY actual successful 27000 Actions artifact 15252026847\n'
 a,b=old.split(marker)
 prefix=a.replace(a.splitlines()[0],'name: Photon 27002 - C OFF reference brightness and extreme highlight shoulder',1).replace('      - TRIGGER_27001.txt','      - TRIGGER_27002.txt',1)
 step='      - name: Seal exact 27002 C OFF reference brightness and highlight handoff\n        run: |\n          python3 -S build_27002_incremental.py seal\n          python3 -S test_27002_source.py --payload\n          python3 -S test_27002_patches.py --payload\n          python3 -S test_27002_sealed_negatives.py\n          python3 -S test_27002_workflow_refs.py\n'
 tail=re.sub(r'27000|27001',lambda m:{'27000':'27001','27001':'27002'}[m[0]],marker+b).replace('15252026847','15275911705').replace('2695 protected','2706 protected').replace('0.9727001-27002','0.9727002-27002').replace('photon-27002-c-off-reference-tone-sharpening','photon-27002-c-off-reference-brightness-highlight').replace('C OFF reference tone and sharpening source','C OFF reference brightness and highlight source')
 return prefix+step+tail
if __name__=='__main__':
 e=expected();assert (R/'.github/workflows/build-27002-change-aware.yml').read_text()==e
 assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27002.txt')==1 and 'ART_ID=15275911705' in (R/'build_27002_incremental.py').read_text()
 print('PASS exact 27001 V2 historical workflow prefix, all compiler/cache/assembly gates preserved')
