#!/usr/bin/env python3
"""Extract exact Java runtime OES ESSL300 probe shader, no SPIR-V substitution."""
from pathlib import Path
import argparse,hashlib,re,json,tempfile,subprocess
from verify_27039_v6_current_glsl import lexical_check
R=Path(__file__).resolve().parent
def sources():
 p=R/'app/src/main/java/com/particlesdevs/photoncamera/ui/camera/views/viewfinder/MainRenderer.java'
 source=p.read_text();assert 'return "#version 300 es";' in source and source.count('SupportedVersion + "\\n #line 1\\n"')==2
 body=source.split('private void iris26872CreateProbe() {',1)[1].split('mIris26872ProbeProgram = loadShader(vs, fs);',1)[0]
 result={}
 for name,stage in [('vs','vert'),('fs','frag')]:
  v=re.search(r'String '+name+r'\s*=\s*((?:"(?:[^"\\]|\\.)*"\s*\+?\s*)+);',body).group(1)
  s='#version 300 es\n #line 1\n'+''.join(json.loads(x) for x in re.findall(r'"(?:[^"\\]|\\.)*"',v));lexical_check(s,'probe.'+stage);result[stage]=s
 assert 'iris27004ProbeZoom' in result['frag'];return result
if __name__=='__main__':
 p=argparse.ArgumentParser();p.add_argument('--audit',action='store_true');p.add_argument('--compile',action='store_true');o=p.parse_args();assert o.audit!=o.compile
 shader=sources()
 print('PASS exact runtime OES probe shader reserved identifier audit')
 if o.compile:
  compiler=next(x for x in (R/'.photon_26904_incremental_work/real_shader_tools/glslang').rglob('*') if x.is_file() and x.name in ('glslang','glslangValidator'))
  assert '16.5.0' in subprocess.check_output([str(compiler),'--version'],text=True)
  out=R/'photon_27039_outputs';out.mkdir(exist_ok=True)
  with tempfile.TemporaryDirectory() as td,(out/'27039_C_PROBE_REAL_GLSL.txt').open('w') as log:
   files=[]
   for stage,text in shader.items():
    f=Path(td)/('probe.'+stage);f.write_text(text);files.append(f);log.write(hashlib.sha256(f.read_bytes()).hexdigest()+' '+f.name+'\n');subprocess.run([str(compiler),'-S',stage,str(f)],stdout=log,stderr=subprocess.STDOUT,check=True)
   subprocess.run([str(compiler),'-l',*map(str,files)],stdout=log,stderr=subprocess.STDOUT,check=True)
   log.write('PASS exact 27039 runtime ESSL300 OES zoom probe compile/link\n')
