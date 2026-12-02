#!/usr/bin/env python3
import sys
import build_27018_incremental as b
R=b.R;assert sys.argv[1:] in [['--payload'],['--live']];live=sys.argv[1]=='--live';root=R if live else R/'handoff_payload_27018'
changed,base,expected=b.scope()
for p in changed:assert b.sha(root/p)==expected[p],p
read=lambda n:(root/next(p for p in changed if p.endswith('/'+n))).read_text()
s=read('GlesMgcRawChromaReconstructionShaders.kt');vertical=s.split('val sabreVertical',1)[1].split('val classify',1)[0];classifier=s.split('val sabreClassify27014',1)[1].split('val reconstruct',1)[0]
assert 'mix(allSum, validSum' not in vertical and 'mix(vec3(1.0), chroma, trust) * y' in vertical and 'oColor = vec4(guide, confidence)' in vertical
assert 'evidence * validEvidence * (1.0-uncertainRepeat)' in classifier
host=read('RawDemosaicProcessor.kt');shader=read('Iris27018ChromaCleanup.kt')
assert 'if (photo1291 && mode == MgcSpatialGpuDenoiseMode.SABRE_DEFAULT)' in host
assert host.index('Iris27018ChromaCleanup.render(')<host.index('val gpuReturnStartNs = System.nanoTime()')
assert 'metadata.colorCorrectionMatrix)' in host and 'MgcGlesSurfaces.deleteTextures(chromaScratch27018, chromaTarget27018)' in host
assert 'for (stage in 0..1)' in shader and 'uCameraToXyz' in shader and 'uXyzToCamera' in shader and 'boundedCamera' in shader and 'coherentLine' in shader
assert 'val correctedTexture = if (transientDenoiseTargetTexture != 0)' in host
for p in base:
 if p.endswith(('/Iris26975CPinnedDonorProEngine.kt','/Iris26978CFinalOutput.kt','/GpuReferenceGainmapProducer.kt','/AdobeCurveToneAlgorithm.kt','/RawSrgbPass.kt','/GlesMgcSharpenShaders.kt','/GlesMgcChromaDenoiseShaders.kt')):assert base[p]==expected[p],p
if live:
 b.exact(R,'27018_EXPECTED_FULL_APP.sha256','live source scope')
 if b.BASE.is_dir():b.exact(b.BASE,'27018_BASE_27017_FULL_APP.sha256','actual predecessor source')
 folder=R/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129'
 stack=(folder/'processor/GlesMgcRawSabreProcessor.kt').read_text();assert 'if (photo1291)' in stack and 'return Iris26998GlesMgcRawSpatialStacker(' in stack
 engine=(folder.parent/'Iris26975CPinnedDonorProEngine.kt').read_text();assert 'colorSpace = renderer.getRawColorSpace(RawRenderingEngine.AdobeCurve)' in engine and 'gpuLinearRgbSource = denoisedSource' in engine and 'rawGpuGainmapProducer.build' in engine
 assert 'workingColorSpace = ColorSpace.ProPhoto' in (folder/'raw/RawRenderingEngine.kt').read_text()
print('PASS exact Photo Sabre-only chroma scope, shared linear handoff, protected 27017 rendering and native/vendor')
