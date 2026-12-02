#!/usr/bin/env python3
"""Exact C Photo-only rendering scope, preserve capture and original reconstruction."""
import sys,hashlib
import build_27016_incremental as b
R=b.R;assert sys.argv[1:] in [['--payload'],['--live']];live=sys.argv[1]=='--live';root=R if live else R/'handoff_payload_27016'
changed,base,expected=b.scope()
for p in changed:assert b.sha(root/p)==expected[p],p
read=lambda n:(root/next(p for p in changed if p.endswith('/'+n))).read_text()
planner=read('Iris26978CFinalOutput.kt');engine=read('Iris26975CPinnedDonorProEngine.kt');gpu=read('GpuReferenceGainmapProducer.kt');source=read('GainmapSource.kt')
assert 'val hdrBalance = strength * smooth27013' in planner and 'val weight=strength*confidence*(1f-hdrBalance)' in planner
assert 'val hdrBalance27016: Float = 0f' in source and 'hdrBalance27016 = balanced27016.hdrBalance' in engine
assert 'if (photo1291) {' in engine and 'hdrBalance27016 = hdrBalance27016,' in engine
assert 'if (uMeasure27013==0) rgb=balanceHdr27016(rgb);' in gpu and 'if (uHdrBalance27016 <= 0.0) return rgb;' in gpu
assert 'retainedHeadroom *= mix(hdrPop,1.0,uHdrBalance27016)*restraint;' in gpu
assert 'uRetune27001 != 0' in gpu and 'RawGainmapMath.MAX_GAIN_RATIO' in gpu
assert 'targetHdrLuma - 1.0' in gpu and 'if (photo1291) transaction.masterSharpening else it' in engine
if live:
 b.exact(R,'27016_EXPECTED_FULL_APP.sha256','live source scope')
 if b.BASE.is_dir():b.exact(b.BASE,'27016_BASE_27015_FULL_APP.sha256','actual predecessor source')
print('PASS exact source seal and C OFF Photo rendering ownership; capture, Sabre, detail, native/vendor and other modes protected')
