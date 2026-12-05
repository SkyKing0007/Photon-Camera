#!/usr/bin/env python3
import sys,xml.etree.ElementTree as ET
import build_27028_incremental as b
R=b.R;assert sys.argv[1:] in [['--payload'],['--live']];live=sys.argv[1]=='--live';root=R if live else R/'handoff_payload_27028'
changed,base,expected=b.scope();assert all(b.sha(root/p)==expected[p] for p in changed)
for name in ('Iris27026NoiseCalibration.kt','Iris26998GlesMgcSabreResolveShaders.kt','Iris27024NoiseSupport.kt','Iris26985CLkrNative.java','GlesIris26983COnLkrBridge.java','CaptureController.java','Iris27027SharpenSupport.kt','GpuReferenceGainmapProducer.kt','GlesMgcSharpenShaders.kt','Jpeg444ExportEncoder.kt'):
 paths=[p for p in base if p.endswith('/'+name)];assert paths,name;assert all(base[p]==expected[p] for p in paths),name
assert all(base[p]==expected[p] for p in base if '/iris26985c_lkr2420/' in p)
def read(name):return (root/next(p for p in changed if p.endswith('/'+name))).read_text()
e=read('Iris26975CPinnedDonorProEngine.kt');r=read('RawDemosaicProcessor.kt');d=read('Iris27024StageDump.kt')
assert 'sharpenSupport27027 = merged.sharpenSupport27027.takeIf { photo1291 }' in e and 'sdrPgtmGuard27028 = photo1291 && preparation.hdrRatio != null' in e
assert 'metadata = sdrMetadata27028' in r and 'metadata = actualMetadata' in r and 'profile_rgb_before_pgtm_' in r and 'pgtm_adobe_fused_' in r
assert 'preserveSubjectExposure(' in read('DngPhotonProfileGainTableAlgorithm.kt') and 'adaptiveFusion27027 != null' in read('RawSceneExposureEstimator.kt')
assert d.count('DngCaptureDiagnostics.makerNote(extraFacts = emptyMap())')==1 and 'DngCaptureDiagnostics.makerNote()' not in d, '27028 V1 missing extraFacts regression'
assert 'private const val MAX_BYTES=4L*1024*1024*1024' in d and 'Executors.newSingleThreadExecutor()' in d and 'waitIdle()' in d and 'application/zstd' in d
assert e.index('exact_pre_jpeg_sdr')<e.index('Jpeg444ExportEncoder.write(')<e.index('Iris26975CDonorMediaStorePublisher.publish(')<e.index('dump.finish()')
assert 'archive_write_' in read('dngCreator.cpp') and 'write_add_filter_zstd' in read('dngCreator.cpp')
xml=ET.fromstring(read('preferences.xml'));key='{http://schemas.android.com/apk/res/android}key';default='{http://schemas.android.com/apk/res/android}defaultValue';cats=[list(n) for n in xml.iter() if any(x.get(key)=='pref_iris_27024_intermediate_dump' for x in n)];assert len(cats)==1;items=cats[0];idx=next(i for i,x in enumerate(items) if x.get(key)=='pref_iris_27024_intermediate_dump');assert idx>0 and items[idx-1].get(key)=='@string/pref_enable_logging_key' and items[idx].get(default)=='false'
if live:b.exact(R,'27028_EXPECTED_FULL_APP.sha256','live source scope')
print('PASS C Photo isolated SDR/diagnostics scope, protected LK-R, gainmap, capture, sharpen and RAW noise authorities')
