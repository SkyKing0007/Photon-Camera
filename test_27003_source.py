#!/usr/bin/env python3
import re,sys,pathlib,textwrap,xml.etree.ElementTree as ET
import build_27003_incremental as b
R=b.R;assert sys.argv[1:] in [["--payload"],["--live"]];live=sys.argv[1]=='--live';root=R if live else R/'handoff_payload_27003'
changed,base,expected=b.scope()
for p in changed:assert b.sha(root/p)==expected[p],p
def get(n):
 p=[x for x in changed if x.endswith('/'+n)];assert len(p)==1,(n,p);return (root/p[0]).read_text()
def old(n):
 p=[x for x in changed if x.endswith('/'+n)];assert len(p)==1;return (b.BASE/p[0]).read_text()
def literal(s,n):return textwrap.dedent(re.search(r'private val '+n+r' = """(.*?)"""',s,re.S).group(1)).strip()
g=get('GpuReferenceGainmapProducer.kt');s=get('Iris26978CFinalOutput.kt');e=get('Iris26975CPinnedDonorProEngine.kt');c=get('CaptureController.java');session=get('Iris26972CCamera2ShutterSession.kt');z=get('Iris26977CPhysicalGeometry.kt');gallery=get('Iris26972CCaptureToGallery.kt')
assert 'fun recalibratePhoto27001' not in s and 'fun recalibratePhoto27003' in g
assert 'getPixels(' not in g[g.index('internal suspend fun recalibratePhoto27003'):g.index('override suspend fun build')]
assert 'copyPixelsFromBuffer(rgba)' in g and 'GLES30.glReadPixels' in g and 'texelFetch(uPhoto,p,0)' in g
assert 'if (photo1291) {\n                preToneSdr27001 = finalSdr\n                sdr = rawGpuGainmapProducer.recalibratePhoto27003' in e
assert 'minOf(target/l,1.0/peak)' in s and 'val photo1291 = !transaction.shutter.night' in e
for k,n in [('X','toneInput27002'),('Y','toneOutput27002'),('S','toneSlope27002')]:
 a=re.search(r'const float '+k+r'\[15\] = float\[15\]\((.*?)\)',g).group(1);v=re.search(n+r' = doubleArrayOf\((.*?)\)',s).group(1);assert list(map(float,a.split(',')))==list(map(float,v.split(',')))
assert 'retainedHeadroom *= 1.0 - 0.15 * extremeHeadroom * shoulder * neutralEvidence;' in g
assert 'if (!night) iris27003CWatchdog(owner' in c and 'if (night) cWatchdog.start();' in c
assert c.index('if (!night) iris27003CWatchdog(owner')<c.index('final int sequenceId = captureSession.captureBurst(requests, onlyC, captureHandler)')
assert 'activity.runOnUiThread(deliver)' in c and 'owner.fenceCancellation27003();' in c and 'owner.recoveryPhase27003()!=2' in c
assert 'mIris27003RetiredCReader=reader; closeCamera(); restartCamera();' in c and 'cameraAck.get() && rawAck.get()' in c
assert 'cHardRecovery27003.get() || !cSequenceFence.takeReleasePermit()' in c and 'cSequenceFence.markNeverSubmitted()' in c
assert 'state != State.COLLECTING || cancelled' in session and '@Volatile private var terminalSent' in session
assert 'phase==1 && owner.processingExpired27003(now)' in c and 'acquisitionBudgetMs+3000L' in c
assert 'freezePhotoZoom27003(' in c and 'zoom27003.outputLocalZoom' in c and 'zoom27003.residualSoftwareZoom' in c
assert 'val jpegGeometry27003' in z and 'val geometry: Iris26975COutputGeometry' in z and 'active / localZoom.toDouble()' in z
assert 'cOutputGeometry = cDonorGeometry.getGeometry();' in c and 'donorGeometry.geometry === output.geometry' in gallery
assert 'metadata = if (transaction.donorGeometry.jpegGeometry27003 !== transaction.donorGeometry.geometry)' in e and 'rawPhysicalOutputSize = transaction.donorGeometry.jpegNativeSize27003' in e
assert 'val physicalCrop = transaction.donorGeometry.physicalCrop' in e and 'defaultCrop = Rect(shutterCrop)' in e
assert 'frozenContrast27003 = if (!night && rawSaver != 2)' in session and 'contrast27003 = transaction.contrast27003' in e
assert 'if (point' not in get('MgcSharpenCurveBuilder.kt') or 'contrast.low' in get('MgcSharpenCurveBuilder.kt')
settings=get('Iris26982CSharpenSettings.java');ui=get('SettingsActivity.java');seek=get('UniversalSeekBarPreference.java')
assert 'LOW_CONTRAST = 4, MAIN_CONTRAST = 5, HIGH_CONTRAST = 6' in settings and 'freezeContrast(' in settings
assert 'preference.setVisible(visible && cameraMode == CameraMode.MOTION);' in ui and 'Math.round(Math.max(0f, Math.min(1f, value))*100f)/100f' in seek
for phrase in ('setPositiveButton("Set"','setNeutralButton("Reset"','setNegativeButton("Cancel"'):assert phrase in seek
for p in changed:
 if p.endswith('.xml'):ET.parse(root/p)
if live:
 b.exact(R,'27003_EXPECTED_FULL_APP.sha256','live source scope')
 if b.BASE.is_dir():
  oldg=old('GpuReferenceGainmapProducer.kt');assert literal(oldg,'VERTEX_SHADER')==literal(g,'VERTEX_SHADER') and literal(oldg,'RAW_LUMA_RESIDUAL_FRAGMENT_SHADER')==literal(g,'RAW_LUMA_RESIDUAL_FRAGMENT_SHADER'),'HDR shader changed'
  oldtone=old('Iris26978CFinalOutput.kt');start='    private val toneInput27001';assert oldtone[oldtone.index(start):oldtone.index('    fun recalibratePhoto27001')]==s[s.index(start):s.index('    fun validateHdrPair')],'original tone scalar oracle differs'
  oldxml=old('preferences.xml');newxml=get('preferences.xml');assert re.sub(r'^.*ns0:key="pref_iris_26982_c_mgc_band_[456]".*\n','',newxml,flags=re.M)==oldxml
print('PASS exact scope, GPU tone/HDR preservation, independent capture recovery ownership, settings and single residual JPEG crop source gates')
