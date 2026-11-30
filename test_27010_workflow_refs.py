from pathlib import Path
import re
R=Path(__file__).resolve().parent
def expected():
 old=(R/'27009_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
 marker='      - name: Fetch ONLY actual successful 27008 Actions artifact 15411374260\n'
 a,b=old.split(marker)
 prefix=a.replace(a.splitlines()[0],'name: Photon 27010 - Adaptive natural rendering and MotionTrace',1).replace('      - TRIGGER_27009.txt','      - TRIGGER_27010.txt',1)
 step='      - name: Seal exact 27010 adaptive rendering handoff\n        run: |\n          python3 -S build_27010_incremental.py seal\n          python3 -S test_27010_source.py --payload\n          python3 -S test_27010_patches.py --payload\n          python3 -S test_27010_sealed_negatives.py\n          python3 -S test_27010_workflow_refs.py\n'
 tail=re.sub(r'27008|27009',lambda m:{'27008':'27009','27009':'27010'}[m[0]],marker+b).replace('15411374260','15424990167').replace('2711 protected','2709 protected').replace('photon-27010-natural-hdr-xml','photon-27010-adaptive-natural-motiontrace').replace('natural HDR and XML configuration source','continuous adaptive rendering and MotionTrace source').replace('0.9727009-27010','0.9727010-27010')
 return prefix+step+tail
if __name__=='__main__':
 e=expected();assert (R/'.github/workflows/build-27010-change-aware.yml').read_text()==e
 assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27010.txt')==1 and 'ART_ID=15424990167' in (R/'build_27010_incremental.py').read_text()
 assert 'apt-get' not in e and '--egl-preflight' not in e and 'host27010/' not in e
 print('PASS exact successful 27009 workflow history, same real compiler/cache/assembly/publication, zero new runner dependencies')
