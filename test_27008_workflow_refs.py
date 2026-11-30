from pathlib import Path
import re
R=Path(__file__).resolve().parent
def expected():
 old=(R/'27007_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
 marker='      - name: Fetch ONLY actual successful 27006 Actions artifact 15297390520\n'
 a,b=old.split(marker)
 prefix=a.replace(a.splitlines()[0],'name: Photon 27008 - MGC denoise external lens direct export',1).replace('      - TRIGGER_27007.txt','      - TRIGGER_27008.txt',1)
 step='      - name: Seal exact 27008 MGC denoise lens and export handoff\n        run: |\n          python3 -S build_27008_incremental.py seal\n          python3 -S test_27008_source.py --payload\n          python3 -S test_27008_patches.py --payload\n          python3 -S test_27008_sealed_negatives.py\n          python3 -S test_27008_workflow_refs.py\n'
 tail=re.sub(r'27006|27007',lambda m:{'27006':'27007','27007':'27008'}[m[0]],marker+b).replace('15297390520','15337181865').replace('2688 protected','2692 protected').replace('photon-27008-lkr-sabre-sharpening','photon-27008-mgc-lens-export').replace('LK-R and adaptive Sabre sharpening source','MGC denoise lens and direct export source')
 return prefix+step+tail

if __name__=='__main__':
 e=expected();assert (R/'.github/workflows/build-27008-change-aware.yml').read_text()==e
 assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27008.txt')==1 and 'ART_ID=15337181865' in (R/'build_27008_incremental.py').read_text()
 assert 'test_27008_host.py' not in e and 'apt-get' not in e and '--egl-preflight' not in e
 print('PASS exact original 27007 workflow history; no new Mesa, Ninja or parser provisioning; real compiler/cache/assembly and publication retained')
