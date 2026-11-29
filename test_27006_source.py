#!/usr/bin/env python3
import sys,re
import build_27006_incremental as b
R=b.R;assert sys.argv[1:] in [['--payload'],['--live']];live=sys.argv[1]=='--live';root=R if live else R/'handoff_payload_27006'
changed,base,expected=b.scope()
for p in changed:assert b.sha(root/p)==expected[p],p
j=next(p for p in changed if p.endswith('CaptureController.java'));e=next(p for p in changed if p.endswith('Iris26981CExposureTracking.java'))
c=(root/j).read_text();t=(root/e).read_text()
start=c.index('    private boolean iris27006CAutomatic()');end=c.index('    private long mMotionUnifiedExposureNs',start);s=c[start:end]
assert 'iris26975CSelectedForMotion()' in s and 'getCurrentExposureValue()==0.0' in s and 'getCurrentISOValue()==0.0' in s
assert 'CONTROL_AE_MODE_ON' in s and 'CONTROL_AE_MODE_OFF' not in s and 'setRepeatingRequest(' not in s and 'builder.set(' not in s
assert 'observeLive27006(' in s and 'shouldSampleLive27006(ts)' in s and 'iris26975CMeterOwnRawAtShutter(chars,physical,ss,iso)' in s
assert 'observeLocked27004(' not in s and 'observeLockedProtection(' not in s and 'beginManual(' not in s
assert 'handler.post(() -> {' in s and 'witness!=mIris26975CProvenRawPreviewRequest' in s and 'mIris26976CCaptureAdmission' in s
assert 'if (iris27006CAutomatic()) return 1f;' in c and 'if (mIris26975CZslPreviewSelected && iris27006CAutomatic()) return null;' in c
assert not re.search(r'mIris26976CLockedPreviewRequest\s*=\s*(?!null\b)[A-Za-z]',c)
assert 'if(!night && !cUserManualExposure && requestReady && cCurrentRaw)' in c and 'Iris26988CExposurePlan.plan(' in c and 'selectedSs=chosen.shutterNs;selectedIso=chosen.iso;' in c
assert 'witness.total.getRequest()!=current' in c and 'ts-sampleTs>150_000_000L' in c and 'sample.get(CaptureResult.SENSOR_SENSITIVITY),measured.get(CaptureResult.SENSOR_SENSITIVITY)' in c
assert 'if(before!=appliedComp) return false;' in t and 'liveBrightVotes>=2' in t and 'strongRelease' in t and 'offset-allowed' in t and '1.50f/step' in t
assert 'cLockedGroup || (cUserManualExposure' in c and 'IRIS_27004_C_NO_VALID_BURST' in c and 'iris27003CWatchdog(owner' in c
if live:
 b.exact(R,'27006_EXPECTED_FULL_APP.sha256','live source scope')
 if b.BASE.is_dir():
  b.exact(b.BASE,'27006_BASE_27005_FULL_APP.sha256','actual predecessor source')
  old=(b.BASE/j).read_text()
  def block(s,a,z):return s[s.index(a):s.index(z,s.index(a))]
  # Entire manual/auto builder policy (including manual full SS/ISO and original antibanding), actual capture/RAW group/recovery paths unchanged.
  for a,z in [('    private void iris26975CApplyPreviewHalOff()', '    public boolean rebuildPreviewBuilder()'),('        final Long exposure = cHighlightDecision.exposureNs;', '    private void iris27003CWatchdog(')]:
   assert block(old,a,z)==block(c,a,z),a
  assert old[old.index('    private void iris27003CWatchdog('):]==c[c.index('    private void iris27003CWatchdog('):]
print('PASS C OFF auto-only live HAL, no AE-OFF/anchor owner, original still planner, exact manual/RAW/watchdog preservation and full source scope')
