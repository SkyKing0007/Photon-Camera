#!/usr/bin/env python3
"""Byte-sealed scope and exact inverse transform of every modified original."""
import sys,hashlib,re
import build_27014_incremental as b
R=b.R;assert sys.argv[1:] in [['--payload'],['--live']];live=sys.argv[1]=='--live';root=R if live else R/'handoff_payload_27014'
changed,base,expected=b.scope()
for p in changed:assert b.sha(root/p)==expected[p],p
read=lambda n:(root/next(p for p in changed if p.endswith('/'+n))).read_text()
check=lambda n,s: (hashlib.sha256(s.encode()).hexdigest()==base[next(p for p in changed if p.endswith('/'+n))])
def one(s,a,c):
 assert s.count(a)==1,a
 return s.replace(a,c,1)
n='GlesMgcRawChromaReconstructionShaders.kt';s=read(n)
m=re.search(r'    val sabreClassify27014 = """\n.*?\n    """\.trimIndent\(\)\n\n',s,re.S);assert m and 'vec4(centre, evidence)' in m[0] and 'shadow * supported * correction' in m[0];assert check(n,s[:m.start()]+s[m.end():]),'original shader or donor resolve changed'
n='Iris26998GlesMgcRawSpatialStacker.kt';s=read(n)
for a,c in [('    private var sabreChromaClassify27014Program = 0\n',''),('finishSourceChroma(sabreChromaVerticalProgram, targets, sabre = true)','finishSourceChroma(sabreChromaVerticalProgram, targets)'),('private fun finishSourceChroma(vertical: Int, targets: IntArray, sabre: Boolean = false) {','private fun finishSourceChroma(vertical: Int, targets: IntArray) {'),('''        if (sabre && sabreChromaClassify27014Program == 0) {
            sabreChromaClassify27014Program = linkProgram(
                GlesMgcRawChromaReconstructionShaders.sabreClassify27014,
                "mgc_sabre_chroma_classify_27014",
            )
        } else if (!sabre && sourceChromaClassifyProgram == 0) {''','        if (sourceChromaClassifyProgram == 0) {'),('val classify = if (sabre) sabreChromaClassify27014Program else sourceChromaClassifyProgram','val classify = sourceChromaClassifyProgram'),('        sabreChromaClassify27014Program = 0\n','')]:s=one(s,a,c)
assert check(n,s),'unapproved stacker behavior changed'
n='GpuReferenceGainmapProducer.kt';s=read(n)
s=one(s,'''                // Restore only the shadow chroma discarded by the legacy reference.
                // The user saturation control and the existing gamut limiter still own the output.
                float shadowColor27014=uMeasure27013==1 ? 0.0 : 1.0-smoothstep(0.06,0.30,target);
''','');s=one(s,'                if(shadowColor27014>0.0) referenceChroma=mix(referenceChroma,1.0,shadowColor27014);\n','');assert check(n,s),'histogram, tone, gainmap or other rendering change'
assert check('version.properties',read('version.properties').replace('0.9727014','0.9727013').replace('VERSION_BUILD=27014','VERSION_BUILD=27013'))
if live:
 b.exact(R,'27014_EXPECTED_FULL_APP.sha256','live source scope')
 if b.BASE.is_dir():b.exact(b.BASE,'27014_BASE_27013_FULL_APP.sha256','actual predecessor source')
 k=R/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/processor'
 owners=[p for p in (R/'app/src').rglob('*.kt') if 'Iris26998GlesMgcRawSpatialStacker(' in p.read_text(errors='strict') and p.name!='Iris26998GlesMgcRawSpatialStacker.kt'];assert owners==[k/'GlesMgcRawSabreProcessor.kt']
 owner=owners[0].read_text();assert 'if (photo1291) {\n            return Iris26998GlesMgcRawSpatialStacker(' in owner and 'return GlesMgcRawSpatialStacker(' in owner
 engine=(k.parent.parent/'Iris26975CPinnedDonorProEngine.kt').read_text();assert 'val photo1291 = !transaction.shutter.night' in engine
 assert 'photo1291 = photo1291' in (k/'GlesMgcRawFusion.kt').read_text()
print('PASS exact inverse source transforms, C OFF Photo Sabre evidence only, protected existing donor reconstruction, histogram, brightness, gainmap and all original non-chroma math')
