#!/usr/bin/env python3
import sys
import build_27019_incremental as b
R=b.R;assert sys.argv[1:] in [['--payload'],['--live']];live=sys.argv[1]=='--live';root=R if live else R/'handoff_payload_27019'
changed,base,expected=b.scope()
for p in changed:assert b.sha(root/p)==expected[p],p
read=lambda n:(root/next(p for p in changed if p.endswith('/'+n))).read_text()
s=read('Iris26998GlesMgcSabreResolveShaders.kt')
assert 'clamp(shaded, 0.0, 1.0)' in s and 'float y = mix(accumulatedY, nativeY, weight)' in s and 'camera *= min(y / nativeY, 1.0 / peak)' in s
assert 'neutralSupport' in s and 'demosaiced = accumulated * (nativeY / accumulatedY)' in s
assert 'uSourceChroma' not in s and 'reconstructSourceChroma' not in s
s=read('Iris26998GlesMgcRawSpatialStacker.kt');body=s.split('private fun renderSabreResolve(',1)[1].split('private fun createSourceChromaTargets',1)[0]
assert 'uConverted' in body and 'uLensShading' in body and 'renderSabreSourceChroma(' not in body and 'uSourceChroma' not in body
assert 'GlesMgcGreenDemosaicShaders.sabreGreenAtColor' in s and 'coherenceScale = sensorSizeGroup27019.coherence' in s
s=read('GlesMgcGreenDemosaicShaders.kt');assert 'int ratioCorrectPair' in s and 'secondWeight(costs * costs)' in s
s=read('Iris26975CPinnedDonorProEngine.kt');assert 'if (photo1291) PhotonSensorSizeGroup.forCapture(' in s and 'metadata.sensorPhysicalWidthMm, metadata.sensorPhysicalHeightMm' in s and 'sensorSizeGroup27019 = sensorSizeGroup27019' in s
assert 'colorSpace = renderer.getRawColorSpace(RawRenderingEngine.AdobeCurve)' in s and 'gpuLinearRgbSource = denoisedSource' in s and 'rawGpuGainmapProducer.build' in s
for n in ('MultiFrameStacker.kt','GlesMgcRawFusion.kt','GlesMgcRawSabreProcessor.kt'):
 assert 'sensorSizeGroup27019' in read(n)
s=read('Iris26998MgcGpuDenoiseConfig.kt');assert 'sabreAtSnr27019' in s and 'chromaAtSnr27019' in s and 'if (useDonorRawMax27015)' in s
for n in ('Iris27018ChromaCleanup.kt','RawDemosaicProcessor.kt','GlesMgcRawChromaReconstructionShaders.kt','Iris26978CFinalOutput.kt','GpuReferenceGainmapProducer.kt','AdobeCurveToneAlgorithm.kt','RawSrgbPass.kt','GlesMgcSharpenShaders.kt','GlesMgcChromaDenoiseShaders.kt'):
 paths=[p for p in base if p.endswith('/'+n)];assert paths,n
 for p in paths:assert base[p]==expected[p],p
if live:
 b.exact(R,'27019_EXPECTED_FULL_APP.sha256','live source scope')
 if b.BASE.is_dir():b.exact(b.BASE,'27019_BASE_27018_FULL_APP.sha256','actual predecessor source')
 folder=R/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129'
 host=(folder/'raw/RawDemosaicProcessor.kt').read_text();assert 'if (photo1291 && mode == MgcSpatialGpuDenoiseMode.SABRE_DEFAULT)' in host and host.index('Iris27018ChromaCleanup.render(')<host.index('val gpuReturnStartNs = System.nanoTime()')
 assert 'workingColorSpace = ColorSpace.ProPhoto' in (folder/'raw/RawRenderingEngine.kt').read_text()
print('PASS Photo-only continuous resolve/profile dispatch; 27018 downstream cleanup and 27017 tone/native/vendor protected')
