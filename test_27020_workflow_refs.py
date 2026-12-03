from pathlib import Path
import re,hashlib
R=Path(__file__).resolve().parent
old=(R/'27019_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
assert hashlib.sha256(old.encode()).hexdigest()=='8bcc07a13120b8defcef4ab77598312bebaa77570cc953b464eb824ead1cbed9'
e=re.sub(r'27018|27019',lambda m:str(int(m[0])+1),old).replace('15667243904','15739918774').replace('2708 protected','2711 protected').replace('Continuous Sabre Resolve and sensor tuning','Adaptive RAW HDR Sabre fusion').replace('photon-27020-sabre-sensor','photon-27020-adaptive-raw-hdr').replace('0.9727019-27020','0.9727020-27020').replace('C OFF Photo Sabre source','C OFF Photo auxiliary RAW source').replace('Seal exact 27020 Sabre handoff','Seal exact 27020 auxiliary RAW handoff').replace('      - name: Revalidate native cache provenance after actual assembleDebug\n        run: python3 -S verify_26906_native_cache.py postflight\n','')
assert (R/'.github/workflows/build-27020-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27020.txt')==1
assert 'ART_ID=15739918774' in (R/'build_27020_incremental.py').read_text()
print('PASS exact successful 27019 workflow derivative; one assembly/publication; duplicate postflight removed only')
