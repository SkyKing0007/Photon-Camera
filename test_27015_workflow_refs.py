from pathlib import Path
import re
R=Path(__file__).resolve().parent
def expected():
 old=(R/'27014_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
 marker='      - name: Fetch ONLY actual successful 27013 Actions artifact 15538398236\n'
 a,b=old.split(marker)
 prefix=a.replace(a.splitlines()[0],'name: Photon 27015 - Upstream Sabre detail tuning',1).replace('      - TRIGGER_27014.txt','      - TRIGGER_27015.txt',1)
 step='      - name: Seal exact 27015 upstream Sabre detail handoff\n        run: |\n          python3 -S build_27015_incremental.py seal\n          python3 -S test_27015_source.py --payload\n          python3 -S test_27015_patches.py --payload\n          python3 -S test_27015_sealed_negatives.py\n          python3 -S test_27015_workflow_refs.py\n'
 tail=re.sub(r'27013|27014|0\.9727013|0\.9727014',lambda m:{'27013':'27014','27014':'27015','0.9727013':'0.9727014','0.9727014':'0.9727015'}[m[0]],marker+b).replace('15538398236','15571512549').replace('photon-27015-shadow-color-latitude','photon-27015-upstream-sabre-detail').replace('Sabre shadow color and FP16 reference chroma source','C OFF Photo Sabre, denoise, sharpening and exposure source').replace('2716 protected','2710 protected')
 return prefix+step+tail
if __name__=='__main__':
 e=expected();assert (R/'.github/workflows/build-27015-change-aware.yml').read_text()==e
 assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27015.txt')==1 and 'ART_ID=15571512549' in (R/'build_27015_incremental.py').read_text()
 assert 'apt-get' not in e and '--egl-preflight' not in e and 'host27015/' not in e
 print('PASS exact successful 27014 workflow history, same real compiler/cache/assembly/publication, zero new runner dependencies')
