from pathlib import Path
import re
R=Path(__file__).resolve().parent
def expected():
 old=(R/'27015_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
 prefix=old.split('      - name: Fail closed on original successful 26923',1)[0]
 prefix=prefix.replace(old.splitlines()[0],'name: Photon 27016 - ArkCam HDR tonal balance',1).replace('      - TRIGGER_27015.txt','      - TRIGGER_27016.txt',1)
 targeted='      - name: Targeted 26903'+old.split('      - name: Targeted 26903',1)[1].split('      - name: Re-run original 26907',1)[0]
 safety='      - name: Verify 26904 V3'+old.split('      - name: Verify 26904 V3',1)[1].split('      # Historical proof only.',1)[0]
 step='      - name: Seal exact 27016 rendering handoff\n        run: |\n          python3 -S build_27016_incremental.py seal\n          python3 -S test_27016_source.py --payload\n          python3 -S test_27016_patches.py --payload\n          python3 -S test_27016_sealed_negatives.py\n          python3 -S test_27016_workflow_refs.py\n'
 marker='      - name: Fetch ONLY actual successful 27014 Actions artifact 15571512549\n'
 tail=marker+old.split(marker,1)[1]
 tail=re.sub(r'27014|27015|0\.9727014|0\.9727015',lambda m:{'27014':'27015','27015':'27016','0.9727014':'0.9727015','0.9727015':'0.9727016'}[m[0]],tail)
 tail=tail.replace('15571512549','15627892734').replace('photon-27016-upstream-sabre-detail','photon-27016-arkcam-hdr-balance').replace('C OFF Photo Sabre, denoise, sharpening and exposure source','C OFF Photo rendering source').replace('2710 protected','2715 protected')
 # Unchanged source tests reuse predecessor receipts instead of repeating native or donor host loops.
 tail=tail.replace('          python3 -S test_26975_v10_minimal_core.py --payload\n','').replace('          python3 -S test_26995_native_host.py\n','')
 return prefix+targeted+safety+step+tail
if __name__=='__main__':
 e=expected();assert (R/'.github/workflows/build-27016-change-aware.yml').read_text()==e
 assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27016.txt')==1 and 'ART_ID=15627892734' in (R/'build_27016_incremental.py').read_text()
 assert 'apt-get' not in e and 'test_27015_latest_preflight.py' not in e
 print('PASS exact change-aware workflow derived from executed 27015: mandatory targeted failures, current shader/NDK/Kotlin/Java/assemble/cache/publication unchanged; recursive history removed')
