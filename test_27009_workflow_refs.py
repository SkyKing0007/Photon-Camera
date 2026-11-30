from pathlib import Path
import re
R=Path(__file__).resolve().parent
def expected():
 old=(R/'27008_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
 marker='      - name: Fetch ONLY actual successful 27007 Actions artifact 15337181865\n'
 a,b=old.split(marker)
 prefix=a.replace(a.splitlines()[0],'name: Photon 27009 - Natural highlight detail and XML restoration',1).replace('      - TRIGGER_27008.txt','      - TRIGGER_27009.txt',1)
 step='      - name: Seal exact 27009 natural HDR and XML handoff\n        run: |\n          python3 -S build_27009_incremental.py seal\n          python3 -S test_27009_source.py --payload\n          python3 -S test_27009_patches.py --payload\n          python3 -S test_27009_sealed_negatives.py\n          python3 -S test_27009_workflow_refs.py\n'
 tail=re.sub(r'27007|27008',lambda m:{'27007':'27008','27008':'27009'}[m[0]],marker+b).replace('15337181865','15411374260').replace('2692 protected','2711 protected').replace('photon-27009-mgc-lens-export','photon-27009-natural-hdr-xml').replace('MGC denoise lens and direct export source','natural HDR and XML configuration source')
 return prefix+step+tail
if __name__=='__main__':
 e=expected();assert (R/'.github/workflows/build-27009-change-aware.yml').read_text()==e
 assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27009.txt')==1 and 'ART_ID=15411374260' in (R/'build_27009_incremental.py').read_text()
 assert 'test_27009_host.py' not in e and 'apt-get' not in e and '--egl-preflight' not in e
 print('PASS exact successful 27008 V6 workflow history, same real compiler/cache/assembly/publication, no new runner dependencies')
