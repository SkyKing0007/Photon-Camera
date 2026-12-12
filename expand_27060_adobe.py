from pathlib import Path
import re,textwrap,struct

def literal(path,name):
 m=re.search(r'\bval '+name+r' = """\n(.*?)\n\s*"""\.trimIndent\(\)',path.read_text(),re.S);assert m,(path,name);return textwrap.dedent(m[1])

def pairs(root):
 raw=root/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw';a=raw/'AdobeCurveToneAlgorithm.kt';e=raw/'RawEngineTonePass.kt';s=e.read_text();v=literal(raw/'RawFullscreenQuad.kt','VERTEX_SHADER');matrix=literal(raw/'RawLinearRcdPass.kt','FRAGMENT_SHADER').replace('${DcpHueSatMapGl.SHADER_FUNCTIONS}',literal(raw/'DcpHueSatMapGl.kt','SHADER_FUNCTIONS'))
 # Exact shader string expansion of the Adobe definition, not alternate test math.
 def body(pattern):
  m=re.search(pattern,s,re.S);assert m,pattern;return textwrap.dedent(m[1])
 common=body(r'val sampler3DPrecision = if \(.*?return """\n(.*?)\n\s*"""\.trimIndent\(\)\.trimStart\(\)')
 prep=body(r'val prepareEngineInputFunction = if \(shaderDefinition.includeAdobeProfilePipeline\) \{\s*"""\n(.*?)\n\s*"""\.trimIndent\(\)')
 uniforms=literal(a,'ADOBE_PROFILE_COMBINED_UNIFORMS').replace('${RawEngineTonePass.PROFILE_EXPOSURE_COMBINED_UNIFORMS}',literal(e,'PROFILE_EXPOSURE_COMBINED_UNIFORMS'))
 for k,val in {'$sampler3DPrecision':'precision highp sampler3D;','${shaderDefinition.engineUniforms}':literal(a,'ADOBE_COMBINED_UNIFORMS'),'${shaderDefinition.profileUniforms}':uniforms,'${shaderDefinition.profileFunctions}':literal(a,'ADOBE_PROFILE_COMBINED_FUNCTIONS'),'${shaderDefinition.engineFunctions}':literal(a,'CURVE_COMBINED_FUNCTIONS')+'\n'+literal(a,'ADOBE_COMBINED_FUNCTIONS'),'$prepareEngineInputFunction':prep}.items():assert common.count(k)==1,k;common=common.replace(k,val)
 common=common[:common.index('const vec3 BW_LUMA')]
 def tail(name):
  chunk=s[s.index('internal fun '+name+'('):];m=re.search(r'return source.substring\(0, cutoff\) \+ """\n(.*?)\n\s*"""\.trimIndent\(\)',chunk,re.S);assert m,name;return textwrap.dedent(m[1])
 pgtm=literal(raw/'DngProfileGainTableRenderShader.kt','GLSL');math=(raw/'RawHdrReferenceMath.kt').read_text();assert 'const val BASE_CURVE_SAMPLE_COUNT = 1024' in math and 'const val SEARCH_START = 20_000f / 65_535f' in math and 'const val PGTM_LINEAR_EXTENSION_START = SEARCH_START' in math
 out={'linear':(v,matrix)}
 for name,fn in [('adobe_sdr','fragmentShader'),('adobe_hdr_reference','hdrReferenceFragmentShader'),('adobe_hdr_curve','hdrBaseCurveFragmentShader')]:
  t=tail(fn).replace('${DngProfileGainTableRenderShader.GLSL}',pgtm).replace('$prepareHdrEngineInput','uProfileToEngineTransform * applyAdobeProfilePipeline(color, true)').replace('${RawHdrReferenceMath.BASE_CURVE_SAMPLE_COUNT}','1024').replace('${RawHdrReferenceMath.PGTM_LINEAR_EXTENSION_START}',str(struct.unpack('f',struct.pack('f',20000/65535))[0])).replace('$engineOutputToLinearSrgb','engineOutput');frag=common+t;assert '$' not in frag and frag.startswith('#version 300 es');out[name]=(v,frag)
 return out
