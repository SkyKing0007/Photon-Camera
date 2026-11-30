#!/usr/bin/env python3
import sys
import build_27009_incremental as b
R=b.R;assert sys.argv[1:] in [['--payload'],['--live']];live=sys.argv[1]=='--live';root=R if live else R/'handoff_payload_27009'
changed,base,expected=b.scope()
for p in changed:assert b.sha(root/p)==expected[p],p
read=lambda n:(root/next(p for p in changed if p.endswith('/'+n))).read_text()
raw=read('RawDemosaicProcessor.kt');srgb=read('RawSrgbPass.kt');capture=read('CaptureController.java');storage=read('SimpleStorageHelper.java');codec=read('Iris26999XmlConfig.java');backup=read('BackupRestoreUtil.java');settings=read('SettingsActivity.java');restore=read('RestorePreference.java')
assert 'photonSharpenTuning.adaptiveMaster27007 &&' in raw and 'borrowedGpuSource != null && actualWidth.toLong() * actualHeight <= 14_000_000L' in raw and '(photonHdrRatio ?: 0f) >= 4f' in raw
assert 'usesGuidedToneUpsample(outputGeometry) && !nativeHdrFinish27009' in raw and 'naturalHighlight27009 = nativeHdrFinish27009' in raw and 'toMgcCurveStrength27007(sharpeningValue)' in raw and 'adjustablePhoto27008 = photo1291' in raw
assert 'val naturalHighlight27009: Boolean = false' in srgb and 'if (uNaturalHighlight27009 != 0)' in srgb
assert 'age <= 150_000_000L' in capture and 'total.getRequest()!=mIris26975CProvenRawPreviewRequest' in capture and 'iris26975CMeterOwnRawAtShutter(cPhysicalCharacteristics,cPhysicalPreview,selectedSs,selectedIso,true)' in capture
assert 'primary:Download/Iris Camera/Configs' in storage and 'takePersistableUriPermission' in storage and 'folder.listFiles()' in storage and 'folder.findFile(name)' in storage
assert 'required.remove("external_lens")' in codec and 'iris27008_external_lens' in backup and 'restoreDocument' in backup and 'OpenDocumentTree()' in settings and 'OpenDocument()' in settings and 'BROWSE_XML' in restore
if live:
 b.exact(R,'27009_EXPECTED_FULL_APP.sha256','live source scope')
 if b.BASE.is_dir():b.exact(b.BASE,'27009_BASE_27008_FULL_APP.sha256','actual predecessor source')
print('PASS exact sealed 27009 scope, bounded native HDR finish, original sharpening/denoise owner, shutter evidence and XML grant/legacy compatibility')
