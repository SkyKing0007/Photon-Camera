from pathlib import Path
import re,textwrap

def add_pgtm_source(root,work):
 raw=root/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw'
 body=re.search(r'\bval CELL_SAMPLES = """\n.*?\n\s*"""\.trimIndent\(\)',(raw/'DngPhotonProfileGainTableAlgorithm.kt').read_text(),re.S).group(0)
 assert body.count('${DcpHueSatMapGl.SHADER_FUNCTIONS}')==1
 target=work/'Iris27023PgtmShader.kt'
 target.write_text('package com.hinnka.mycamera.processor.experimentc.original129.raw\nobject Iris27023PgtmShader {\n'+body+'\n}\n')
 return target

def add_literals(root,out):
 raw=root/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw'
 def literal(path,name):
  m=re.search(r'\bval '+name+r' = """\n(.*?)\n\s*"""\.trimIndent\(\)',path.read_text(),re.S);assert m;return textwrap.dedent(m.group(1))+'\n'
 for name in ('Iris27018ChromaCleanup','Iris27023AuxiliaryLateResolve'):
  (out/(name+'.frag')).write_text(literal(raw/(name+'.kt'),'shader'))
  (out/(name+'.vert')).write_text(literal(raw/'RawFullscreenQuad.kt','VERTEX_SHADER'))
 (out/'RawLinearUintToFloatPass27023.comp').write_text(literal(raw/'RawLinearUintToFloatPass.kt','COMPUTE_SHADER'))

 (out/'Iris27023AuxiliaryLateResolve__encodeUnified27040.frag').write_text(literal(raw/'Iris27023AuxiliaryLateResolve.kt','encodeUnified27040'))
 (out/'Iris27023AuxiliaryLateResolve__encodeUnified27040.vert').write_text(literal(raw/'RawFullscreenQuad.kt','VERTEX_SHADER'))

 # Pair the Kotlin-expanded actual fragment with its actual production vertex.
 (out/'Iris27034RawOutputShader__getFRAGMENT_SHADER.vert').write_text(literal(raw/'RawFullscreenQuad.kt','VERTEX_SHADER'))

def add_raw_output_source(root,work):
 raw=root/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw'
 body=re.search(r'\bval FRAGMENT_SHADER = """\n.*?\n\s*"""\.trimIndent\(\)',(raw/'RawOutputPass.kt').read_text(),re.S).group(0)
 assert body.count('${GlesLanczosResampling.sampleRgb.prependIndent("            ")}')==1
 target=work/'Iris27034RawOutputShader.kt'
 target.write_text('package com.hinnka.mycamera.processor.experimentc.original129.raw\nimport com.hinnka.mycamera.processor.experimentc.original129.processor.GlesLanczosResampling\nobject Iris27034RawOutputShader {\n'+body+'\n}\n')
 return target
