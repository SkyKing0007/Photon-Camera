from pathlib import Path
import re
R=Path(__file__).resolve().parent
old=(R/'27063_SUCCESSFUL_EXECUTED_WORKFLOW_REFERENCE.yml').read_text()
e=re.sub(r'27062|27063',lambda m:{'27062':'27063','27063':'27076'}[m[0]],old)
e=e.replace('16639319019','16681908436').replace('0.9727063-27076','0.9727076-27076').replace('2751 protected','2507 protected').replace('Private ZSL RAW ownership and OEM HAL WB','Highlight continuity and C-only cleanup').replace('photon-27076-zsl-wb','photon-27076-highlight-c-only')
e=e.replace('          python3 -S test_26903_modes.py .\n','').replace('          python3 -S test_27076_patches.py --frozen\n','          python3 -S test_27076_patches.py --frozen\n          python3 -S test_26903_modes.py .\n').replace('Restore source-verified original 27063 two-ABI RawLens release native binaries','Confirm retired A/B RawLens staging absent; retain private C inputs')
assert (R/'.github/workflows/build-27076-change-aware.yml').read_text()==e
assert e.count('actions/upload-artifact@v4')==1 and e.count(':app:assembleDebug --stacktrace')==1 and e.count('      - TRIGGER_27076.txt')==1
assert 'ART_ID=16681908436' in (R/'build_27076_incremental.py').read_text()
print('PASS exact successful 27063 workflow derivative; same compiler/cache/assembly/publication mechanics')
