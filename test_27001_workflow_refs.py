from pathlib import Path
import re
R=Path(__file__).resolve().parent
def expected():
 old=(R/'27000_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
 marker='      - name: Fetch ONLY actual successful 26999 Actions artifact 15223663522\n'
 a,b=old.split(marker)
 prefix=a.replace(a.splitlines()[0],'name: Photon 27001 - C OFF reference tone, HDR and sharpening',1).replace('      - TRIGGER_27000.txt','      - TRIGGER_27001.txt',1)
 step='      - name: Seal exact 27001 C OFF reference tone and settings handoff\n        run: |\n          python3 -S build_27001_incremental.py seal\n          python3 -S test_27001_source.py --payload\n          python3 -S test_27001_patches.py --payload\n          python3 -S test_27001_sealed_negatives.py\n          python3 -S test_27001_workflow_refs.py\n'
 tail=re.sub(r'26999|27000',lambda m:{'26999':'27000','27000':'27001'}[m[0]],marker+b).replace('15223663522','15252026847').replace('2697 protected','2695 protected').replace('0.9727000-27001','0.9727001-27001').replace('photon-27001-c-off-sabre-lens-sensitivity','photon-27001-c-off-reference-tone-sharpening').replace('C OFF Sabre chroma and lens sensitivity source','C OFF reference tone and sharpening source')
 return prefix+step+tail
if __name__=='__main__':
 e=expected();assert (R/'.github/workflows/build-27001-change-aware.yml').read_text()==e
 assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27001.txt')==1 and 'ART_ID=15252026847' in (R/'build_27001_incremental.py').read_text()
 print('PASS exact 27000 historical workflow prefix, all compiler/cache/assembly gates preserved')
