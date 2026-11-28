import argparse,json,xml.etree.ElementTree as ET
import build_27001_incremental as b
p=argparse.ArgumentParser();g=p.add_mutually_exclusive_group(required=True);g.add_argument('--live',action='store_true');g.add_argument('--payload',action='store_true');o=p.parse_args();changed,base,expected=b.scope();R=b.R if o.live else b.R/'handoff_payload_27001'
if o.live:b.exact(R,'27001_EXPECTED_FULL_APP.sha256','27001 live source')
else:assert all(b.sha(R/f)==expected[f] for f in changed)
assert len(changed)==14 and base.keys()==expected.keys()
D='app/src/main/java/com/hinnka/mycamera/processor/'
J='app/src/main/java/com/particlesdevs/photoncamera/'
def read(p):return (R/p).read_text()
def has(p,*tokens):
 s=read(p);assert all(x in s for x in tokens),(p,[x for x in tokens if x not in s]);return s
s=has(D+'experimentc/Iris26975CPinnedDonorProEngine.kt','val photo1291 = !transaction.shutter.night','useLensSensitivity = photo1291','rawRenderingEngine = RawRenderingEngine.AdobeCurve','if (photo1291) transaction.masterSharpening else it','if (photo1291) {\n                preToneSdr27001 = finalSdr','recalibratePhoto27001(finalSdr, transaction.shadows27001)','sdrBase = checkNotNull(sdr)','preToneSdr27001 = preToneSdr27001','Iris26994COffWatermark.apply','Jpeg444ExportEncoder.write(\n                checkNotNull(sdr)')
assert s.index('recalibratePhoto27001(finalSdr')<s.index('sdrBase = checkNotNull(sdr)')<s.index('Iris26994COffWatermark.apply')<s.index('Jpeg444ExportEncoder.write(')
has(D+'Iris26972CCamera2ShutterSession.kt','frozenMasterSharpening = if (!night && rawSaver != 2)','frozenShadows27001 = if (!night && rawSaver != 2)','freezeMaster(','currentCOffShadow27001()','frozenMasterSharpening, frozenShadows27001)')
has(D+'Iris26972CCaptureToGallery.kt','(!shutter.night || (masterSharpening == 0.20f && shadows27001 == 0f))','watermarkEnabled, denoise1291, masterSharpening, shadows27001,')
has(D+'experimentc/Iris26978CFinalOutput.kt','shadows in -1f..1f','0.80f * shadows * toe * toe * toe','table[(v ushr 16) and 255]','table[(v ushr 8) and 255]','table[v and 255]','source.getPixels','target.setPixels')
has(D+'experimentc/original129/hdr/GainmapSource.kt','val preToneSdr27001: Bitmap? = null')
has(D+'experimentc/original129/hdr/GpuReferenceGainmapProducer.kt','smoothstep(0.40, 0.80, originalSdrLuma)','(strengthRatio - 1.0) * (originalSdrLuma + uOffset)','min(uMaxGainRatio, 1.0 + retainedHeadroom / (sdrLuma + uOffset))','if (preToneTexture != 0) 1 else 0','preToneUpload?.recycleIfTemporary()')
has(J+'processing/processor/IrisMotionSettings.java','currentCOffShadow27001()','snap01(getFloat(sm, KEY_SHADOWS, 0f), -1f, 1f)')
has(J+'settings/Iris26982CSharpenSettings.java','MASTER = 3','MASTER_DEFAULT = 0.20f','band == MASTER ? 1f : 2f','Math.round(Math.max(0f, Math.min(1f, value))*10f)/10f','freezeMaster(')
has(J+'ui/settings/SettingsActivity.java','master.setVisible(visible && cameraMode == CameraMode.MOTION)','master.setRuntimeMaxValue(1f)')
has(J+'ui/settings/custompreferences/UniversalSeekBarPreference.java','pref_iris_26982_c_mgc_band_3','%.2f','Math.round(Math.max(0f, Math.min(1f, value)) * 10f) / 10f')
root=ET.parse(R/'app/src/main/res/xml/preferences.xml').getroot();attrs=lambda e:{k.split('}')[-1]:v for k,v in e.attrib.items()};rows=[attrs(e) for e in root.iter()];keys=[r.get('key') for r in rows];master=rows[keys.index('pref_iris_26982_c_mgc_band_3')];shadow=rows[keys.index('pref_iris_shadows')];band=rows[keys.index('pref_iris_26982_c_mgc_band_0')];assert keys.index('pref_iris_26982_c_mgc_band_3')<keys.index('pref_iris_26982_c_mgc_band_0');assert (master['minValue'],master['maxValue'],master['stepPerUnit'])==('0.0','1.0','10');assert (shadow['minValue'],shadow['maxValue'])==('-1.0','1.0');assert master['icon']==band['icon'] and master['layout']==band['layout']
s=read('app/src/main/res/values/strings.xml');assert all(x in s for x in ['Master Sharpening Control','Sharpening - Fine Detail','Sharpening - Medium Detail','Sharpening - High Detail','Controls the overall sharpening alongside the sharpening levels.'])
for line in (b.R/'27001_FORWARD_FULLINDEX.patch').read_text().splitlines():
 if line.startswith(('+','-')) and not line.startswith(('+++','---')):assert not any(k in line.lower() for k in ['pref_iris_saturation','saturationvalue','vibrance','colorfulness']),line
if o.live:
 for f in ['original129/raw/RawSceneExposureEstimator.kt','original129/raw/RawDemosaicProcessor.kt','original129/processor/GlesMgcRawChromaReconstructionShaders.kt']:
  path=D+'experimentc/'+f;assert base[path]==expected[path]==b.sha(R/path)
print('PASS exact source, protected sensor/chroma, Photo-only tone/master/shadow, HDR base and rebasing, UI range and ordering')
