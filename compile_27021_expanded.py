#!/usr/bin/env python3
import pathlib,subprocess,hashlib,tempfile,sys,os,re
from verify_27021_v6_current_glsl import lexical_check
R=pathlib.Path(__file__).resolve().parent; OUT=R/'photon_27021_outputs';OUT.mkdir(exist_ok=True)
compiler=next(p for p in (R/'.photon_26904_incremental_work/real_shader_tools/glslang').rglob('*') if p.is_file() and p.name in ('glslang','glslangValidator'))
assert '16.5.0' in subprocess.check_output([str(compiler),'--version'],text=True)
log=OUT/'27021_EXPANDED_REAL_GLSL_SPIRV.txt'
with tempfile.TemporaryDirectory(prefix='27021-expanded-') as td,log.open('w') as out:
 t=pathlib.Path(td);srcdir=t/'expanded'
 def run(*cmd):
  cmd=list(map(str,cmd));out.write('RUN '+' '.join(cmd)+'\n');out.flush();subprocess.run(cmd,cwd=R,stdout=out,stderr=subprocess.STDOUT,check=True)
 run('kotlinc',R/'Emit27021.kt',*[R/p for p in (R/'27021_SHADER_KOTLIN_FILES.txt').read_text().splitlines()],'-include-runtime','-d',t/'emit.jar')
 run('java','-jar',t/'emit.jar',srcdir,*(R/'27021_SHADER_OBJECTS.txt').read_text().splitlines())
 import textwrap
 def literal(path,name):
  m=re.search(r'\bval '+name+r' = """\n(.*?)\n\s*"""\.trimIndent\(\)',path.read_text(),re.S);assert m;return textwrap.dedent(m.group(1))+'\n'
 raw=R/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw'
 (srcdir/'Iris27018ChromaCleanup.frag').write_text(literal(raw/'Iris27018ChromaCleanup.kt','shader'))
 (srcdir/'Iris27018ChromaCleanup.vert').write_text(literal(raw/'RawFullscreenQuad.kt','VERTEX_SHADER'))
 want=dict((p,h) for h,p in (l.split('  ',1) for l in (R/'27021_EXPANDED_SHADER.sha256').read_text().splitlines()));got={p.name:hashlib.sha256(p.read_bytes()).hexdigest() for p in srcdir.iterdir()};assert got==want
 # Compare the three new shader bodies against canonical upstream cab9d7a1; only
 # declaration order, whitespace and comments differ in the isolated port.
 for name,expected in [('Quads','003a3930849e4f79'),('Horizontal','209a10a8d803b4eb')]:
  source=(srcdir/('GlesMgcRawChromaReconstructionShaders__getSabre'+name+'.frag')).read_text()
  canonical=re.sub(r'//[^\n]*|/\*[\s\S]*?\*/','',source)
  canonical=re.sub(r'\s','',canonical).replace('uniformhighpsampler2DuQuadRgb;uniformivec2uRawSize;','uniformivec2uRawSize;uniformhighpsampler2DuQuadRgb;')
  h=14695981039346656037
  for c in canonical:h=((h^ord(c))*1099511628211)&((1<<64)-1)
  assert f'{h:016x}'==expected,name
 out.write('PASS 2/2 unchanged canonical upstream Sabre shader bodies; revised vertical pinned by exact emitted manifest\n')
 for tool in (compiler,'spirv-opt','spirv-val'):run(tool,'--version')
 for p in sorted(srcdir.iterdir()):
  stage=p.suffix[1:];assert stage in ('vert','frag','comp');s=p.read_text();lexical_check(s,p.name);run(compiler,'-S',stage,p)
  converted=t/('converted.'+p.name);converted.write_text(s.replace('#version 300 es','#version 310 es',1));run(compiler,'-S',stage,converted)
  spv=t/(p.name+'.spv');opt=t/(p.name+'.opt.spv');run(compiler,'-G','--auto-map-locations','--auto-map-bindings','-S',stage,'-o',spv,converted);run('spirv-val','--target-env','opengl4.5',spv);run('spirv-opt','--target-env=opengl4.5','-O',spv,'-o',opt);run('spirv-val','--target-env','opengl4.5',opt)
  if stage=='frag':run(compiler,'-l',p.with_suffix('.vert'),p)
 out.write('PASS 27021 exact expanded donor shader GLSL/SPIR-V compile/opt/val and pair link\n')
print(log.read_text().splitlines()[-1])
