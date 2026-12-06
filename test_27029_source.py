#!/usr/bin/env python3
import sys
import build_27029_incremental as b
R=b.R;assert sys.argv[1:] in [['--payload'],['--live']];live=sys.argv[1]=='--live';root=R if live else R/'handoff_payload_27029'
changed,base,expected=b.scope();assert all(b.sha(root/p)==expected[p] for p in changed)
for name in ('Iris27026NoiseCalibration.kt','Iris26998GlesMgcSabreResolveShaders.kt','Iris27024NoiseSupport.kt','Iris26985CLkrNative.java','GlesIris26983COnLkrBridge.java','CaptureController.java','Iris27027SharpenSupport.kt','GpuReferenceGainmapProducer.kt','GlesMgcSharpenShaders.kt','Jpeg444ExportEncoder.kt','DngPhotonProfileGainTableAlgorithm.kt','DngProfileGainTableMap.kt','Iris27028SdrPolicy.kt','RawSrgbPass.kt','RawSceneExposureEstimator.kt','RawSceneExposureMatcher.kt','preferences.xml'):
 paths=[p for p in base if p.endswith('/'+name)];assert paths,name;assert all(base[p]==expected[p] for p in paths),name
assert all(base[p]==expected[p] for p in base if '/iris26985c_lkr2420/' in p)
def read(name):return (root/next(p for p in changed if p.endswith('/'+name))).read_text()
e=read('Iris26975CPinnedDonorProEngine.kt');r=read('RawDemosaicProcessor.kt');d=read('Iris27024StageDump.kt');s=read('Iris27020SabreAuxiliaryShaders.kt');k=read('Iris26998GlesMgcRawSpatialStacker.kt');late=read('Iris27023AuxiliaryLateResolve.kt')
assert 'sharpenSupport27027 = merged.sharpenSupport27027.takeIf { photo1291 }' in e and 'sdrPgtmGuard27028 = photo1291 && preparation.hdrRatio != null' in e
assert 'metadata = sdrMetadata27028' in r and 'metadata = actualMetadata' in r and 'profile_rgb_before_pgtm_' in r and 'pgtm_adobe_fused_' in r
assert d.count('DngCaptureDiagnostics.makerNote(extraFacts = emptyMap())')==1 and 'DngCaptureDiagnostics.makerNote()' not in d, '27028 V1 missing extraFacts regression'
assert 'private const val MAX_BYTES=4L*1024*1024*1024' in d and 'Executors.newSingleThreadExecutor()' in d and 'waitIdle(deadline)' in d and 'application/zstd' in d and 'BUSY_TIMEOUT_MS=120_000L' in d and 'ARCHIVE_TIMEOUT_MS=600_000L' in d
assert 'finally{reserved.set(false)}' in d and 'finally { Iris27024StageDump.captureEnded() }' in e and 'Queued after JPEG publication' in d
assert e.index('exact_pre_jpeg_sdr')<e.index('Jpeg444ExportEncoder.write(')<e.index('Iris26975CDonorMediaStorePublisher.publish(')<e.index('dump.finish()')
assert 'write_set_filter_option(a,"zstd","compression-level","3")' in read('dngCreator.cpp')
assert 'shortAlpha=smoothstep(0.90,0.98,refPeak)*confidence*rawSupport;' in s and 'a=min(a,texelFetch(uMask,q,0).r);' in s and s.count('smoothstep(4.0,12.0,float(d))')==2
assert 'if(gainCount27020==0)scene27020=accumulatedColor' in k and 'counts[2]==0L' in k and 'rangeScale27020=1f' in k
assert 'mergeWeight27029,calibration,group[0],group[1]' in k and 'GLES30.GL_R8,GLES30.GL_LINEAR)' in k and 'short_resolved_feathered_rgba' in k
assert 'if(h.a>0.001 && !any(isnan(h)) && !any(isinf(h)))' in late
assert '04_post_auxiliary_resolve' in r and '04_post_auxiliary_encoding' in r
if live:b.exact(R,'27029_EXPECTED_FULL_APP.sha256','live source scope')
print('PASS C Photo isolated highlight/diagnostics scope, protected LK-R, SDR/HDR, capture, sharpen and RAW noise authorities')
