#!/usr/bin/env python3
import sys,xml.etree.ElementTree as ET
import build_27031_incremental as b
R=b.R;assert sys.argv[1:] in [['--payload'],['--live']];live=sys.argv[1]=='--live';root=R if live else R/'handoff_payload_27031'
changed,base,expected=b.scope();assert all(b.sha(root/p)==expected[p] for p in changed)
for name in ('Iris27026NoiseCalibration.kt','Iris26998GlesMgcSabreResolveShaders.kt','Iris27024NoiseSupport.kt','Iris26985CLkrNative.java','GlesIris26983COnLkrBridge.java','CaptureController.java','Iris27027SharpenSupport.kt','GpuReferenceGainmapProducer.kt','GlesMgcSharpenShaders.kt','Jpeg444ExportEncoder.kt','DngPhotonProfileGainTableAlgorithm.kt','DngProfileGainTableMap.kt','Iris27028SdrPolicy.kt','RawSrgbPass.kt','RawSceneExposureEstimator.kt','RawSceneExposureMatcher.kt','AdobeCurveToneAlgorithm.kt','RawEngineTonePass.kt','preferences.xml','Iris27023AuxiliaryLateResolve.kt','dngCreator.cpp','Iris27020CAuxiliaryRawSpool.kt','Iris27020CAuxiliaryPolicy.java','CameraActivity.java','AndroidManifest.xml'):
 paths=[p for p in base if p.endswith('/'+name)];assert paths,name;assert all(base[p]==expected[p] for p in paths),name
assert all(base[p]==expected[p] for p in base if '/cpp/' in p or '/jniLibs/' in p or '/assets/' in p)
def read(name):return (root/next(p for p in changed if p.endswith('/'+name))).read_text()
c=read('Iris27023RawCalibration.kt');k=read('Iris26998GlesMgcRawSpatialStacker.kt');s=read('Iris27020SabreAuxiliaryShaders.kt');d=read('Iris27024StageDump.kt');svc=read('Iris27030DiagnosticArchiveService.kt');e=read('Iris26975CPinnedDonorProEngine.kt')
assert 'val old=qualifyMetadata(' in c and 'phase_response_disagreement' in c and 'scales[c]=(1-offset)/(1+fit.slope)' in c and 'ratio*common>=1.0' in c and 'gridWidth27031' in c and 'blockResiduals' in c
assert 'ratio*=fit.exposureCorrection27030' in k and k.index('ratio*=fit.exposureCorrection27030')<k.index('uniform1f(activeAlignment27023,"uExposureScale",ratio)') and 'noiseFrame27024(calibration,null,ratio)' in k
assert 'frameWeight=min(frameWeight,texelFetch(uRejection,center,0).r);' in s and 'oWeight=min(center,sum/weights);' in s and s.count('smoothstep(0.0,4.0,float(d))')==2
assert all(x in s for x in ('uShortCandidate0','uShortCandidate1','uShortNoiseShot0','uShortNoiseRead0','rawSupport','uReverseFlow'))
assert 'if(gainCount27020==0)scene27020=accumulatedColor' in k and 'counts[2]==0L' in k and 'rangeScale27020=1f' in k
assert 'mergeWeight27029,calibration,group[0],group[1]' in k and 'short_resolved_feathered_rgba' in k and 'shortCandidate27031' in k
assert d.count('DngCaptureDiagnostics.makerNote(extraFacts = emptyMap())')==1 and 'DngCaptureDiagnostics.makerNote()' not in d, '27028 V1 missing extraFacts regression'
assert 'private const val MAX_BYTES=512L*1024*1024' in d and 'noBackupFilesDir' in d and 'marker.renameTo(File(dir,".ready"))' in d and 'Queued after JPEG publication' in d
assert svc.index('while(!ready.isFile)')<svc.index('ZipOutputStream(DigestOutputStream') and 'START_REDELIVER_INTENT' in svc and 'Executors.newSingleThreadExecutor()' in svc and 'application/zip' in svc and 'zip.setLevel(0)' in svc and 'BUSY_TIMEOUT_MS=120_000L' in svc and 'ARCHIVE_TIMEOUT_MS=600_000L' in svc and 'actual.digest().contentEquals(expected)' in svc and 'if(committed||!ready.isFile)dir.deleteRecursively()' in svc
assert 'dump.referenceRegions(' in e and 'f===reference || f.auxiliaryRole27020!=null' in e
assert e.index('exact_pre_jpeg_sdr')<e.index('Jpeg444ExportEncoder.write(')<e.index('Iris26975CDonorMediaStorePublisher.publish(')<e.index('dump.finish()')
assert 'finally { Iris27024StageDump.captureEnded() }' in e
if live:
 b.exact(R,'27031_EXPECTED_FULL_APP.sha256','live source scope')
 p=(R/next(p for p in base if p.endswith('/Iris27020CAuxiliaryPolicy.java'))).read_text();ui=(R/next(p for p in base if p.endswith('/CameraActivity.java'))).read_text()
 assert 'hasCoherentHighlight' in p and 'return actualSs==p.normalShutterNs && actualIso==r.iso' in p and 'new Request(Role.SHADOW_GAIN,normalSs,probe)' in p and 'resumePending(this)' in ui
 xml=ET.parse(R/'app/src/main/AndroidManifest.xml').getroot();a='{http://schemas.android.com/apk/res/android}'
 assert {'android.permission.FOREGROUND_SERVICE','android.permission.FOREGROUND_SERVICE_DATA_SYNC'}<={x.attrib[a+'name'] for x in xml.findall('uses-permission')}
 service=next(x for x in xml.findall('application/service') if x.attrib[a+'name'].endswith('.Iris27030DiagnosticArchiveService'))
 assert service.attrib[a+'exported']=='false' and service.attrib[a+'foregroundServiceType']=='dataSync' and service.attrib[a+'stopWithTask']=='false'
print('PASS C OFF clipped-reference support, calibration transport, bounded diagnostic ZIP and protected rendering/capture/native ownership')
