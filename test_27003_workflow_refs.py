from pathlib import Path
import re
R=Path(__file__).resolve().parent
def expected():
 old=(R/'27002_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
 marker='      - name: Fetch ONLY actual successful 27001 Actions artifact 15275911705\n'
 a,b=old.split(marker)
 prefix=a.replace(a.splitlines()[0],'name: Photon 27003 - C OFF GPU tone, capture recovery, contrast and optical zoom',1).replace('      - TRIGGER_27002.txt','      - TRIGGER_27003.txt',1)
 step='      - name: Seal exact 27003 C OFF GPU tone, capture recovery, contrast and zoom handoff\n        run: |\n          python3 -S build_27003_incremental.py seal\n          python3 -S test_27003_source.py --payload\n          python3 -S test_27003_patches.py --payload\n          python3 -S test_27003_sealed_negatives.py\n          python3 -S test_27003_workflow_refs.py\n'
 tail=re.sub(r'27001|27002',lambda m:{'27001':'27002','27002':'27003'}[m[0]],marker+b).replace('15275911705','15279278637').replace('2706 protected','2693 protected').replace('0.9727002-27003','0.9727003-27003').replace('photon-27003-c-off-reference-brightness-highlight','photon-27003-c-off-gpu-tone-recovery-contrast-zoom').replace('C OFF reference brightness and highlight source','C OFF GPU tone, capture recovery, contrast and zoom source')
 return prefix+step+tail
if __name__=='__main__':
 e=expected();assert (R/'.github/workflows/build-27003-change-aware.yml').read_text()==e
 assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27003.txt')==1 and 'ART_ID=15279278637' in (R/'build_27003_incremental.py').read_text()
 print('PASS exact 27002 executed workflow prefix, historical tests, compiler/cache/assembly and single publication gates preserved')
