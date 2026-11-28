#!/usr/bin/env python3
import sys,pathlib,re
import build_27002_incremental as b
R=b.R
assert sys.argv[1:] in [['--payload'],['--live']]
mode=sys.argv[1]; root=R if mode=='--live' else R/'handoff_payload_27002'
changed,base,expected=b.scope()
for p in changed: assert b.sha(root/p)==expected[p],p
s=(root/b.ALLOWED_MODIFIED[0]).read_text();g=(root/b.ALLOWED_MODIFIED[1]).read_text()
assert 'photoTonePixel27002(legacyTone)' in s and 'minOf(target/l,1.0/peak)' in s and 'val table = photoToneLut27001(shadows)' in s
assert 'if (uRetune27001 != 0)' in g and 'retainedHeadroom *= 1.0 - 0.15 * extremeHeadroom * shoulder * neutralEvidence;' in g
assert 'if (preToneTexture != 0) 1 else 0' in g
if mode=='--live':
 b.exact(R,'27002_EXPECTED_FULL_APP.sha256','live source scope')
 e=next((root/'app').rglob('Iris26975CPinnedDonorProEngine.kt')).read_text()
 assert 'if (photo1291) {\n                preToneSdr27001 = finalSdr\n                sdr = Iris26978CFinalOutput.recalibratePhoto27001(finalSdr, transaction.shadows27001)' in e
 assert re.search(r'val photo1291\s*=\s*!.*night',e,re.I), 'photo gate'
 if b.BASE.is_dir():
  p=b.ALLOWED_MODIFIED[1]; old=(b.BASE/p).read_text(); new=g
  a=new.index('                    // 27002:'); z=new.index('                    strengthRatio = min',a)
  stripped=new[:a]+new[z:]
  stripped=stripped.replace('                vec3 originalEncoded = vec3(0.0);\n','').replace('                    originalEncoded = texture(uPreToneSdrTexture, vTexCoord).rgb;\n                    originalSdrLuma = max(dot(srgbToLinear(originalEncoded), LINEAR_SRGB_LUMA), 0.0);','                    originalSdrLuma = max(dot(srgbToLinear(texture(uPreToneSdrTexture, vTexCoord).rgb), LINEAR_SRGB_LUMA), 0.0);')
  assert stripped==old,'unexpected changes to non-target HDR shader path'

print('PASS exact C OFF source allowlist, photo gate, common RGB gain and limited HDR shoulder')
