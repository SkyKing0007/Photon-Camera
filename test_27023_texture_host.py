from pathlib import Path
import tempfile,subprocess,re
R=Path(__file__).resolve().parent
source=next((R/'app').rglob('Iris26998GlesMgcRawSpatialStacker.kt')).read_text()
old=next((R/'.photon_27023_work/authority_27022/app').rglob('Iris26998GlesMgcRawSpatialStacker.kt')).read_text()
def extract(s):return s.split('    private fun estimatedTextureBytes(spec: TextureSpec): Long {',1)[1].split('\n    }',1)[0]
new=extract(source);assert new==extract(old)
assert new.count('            GLES30.GL_RGBA8,\n')==1
before=new.replace('            GLES30.GL_RGBA8,\n','',1)
names=sorted(set(re.findall(r'GLES30\.(GL_[A-Z0-9_]+)',new)))
# Actual OpenGL ES format constants; distinct values and exact failure reproduction.
values={'GL_R8':0x8229,'GL_R16F':0x822D,'GL_R16I':0x8233,'GL_R16UI':0x8234,'GL_R32F':0x822E,'GL_RG16F':0x822F,'GL_RGBA8':0x8058,'GL_RGBA8UI':0x8D7C,'GL_RGB10_A2':0x8059,'GL_RGB16UI':0x8D77,'GL_RGBA16F':0x881A,'GL_RGBA16UI':0x8D76,'GL_RGBA32F':0x8814,'GL_RGBA32UI':0x8D70}
assert set(names)==set(values)
code='object GLES30 {\n'+''.join(f'const val {n}={v}\n' for n,v in values.items())+'}\ndata class TextureSpec(val width:Int,val height:Int,val internalFormat:Int)\n'
code+='fun previous(spec:TextureSpec):Long {'+before+'\n}\nfun current(spec:TextureSpec):Long {'+new+'\n}\n'
code+='fun main(){\nval spec=TextureSpec(4000,3000,GLES30.GL_RGBA8)\ncheck(runCatching{previous(spec)}.exceptionOrNull()?.message?.contains("0x8058")==true)\ncheck(current(spec)==48000000L)\n'
code+='\n'.join(f'check(current(TextureSpec(4000,3000,GLES30.{n}))==previous(TextureSpec(4000,3000,GLES30.{n})))' for n in names if n!='GL_RGBA8')
code+='\ncheck(runCatching{current(TextureSpec(1,1,0))}.isFailure)\nprintln("PASS exact 27021 crash reproduced from exact retained 27022 accounting function minus the historical missing entry; 27022 RGBA8 correction retained; all 13 prior accounting entries preserved; unknown fails closed")\n}'
with tempfile.TemporaryDirectory() as td:
 t=Path(td);(t/'Test.kt').write_text(code);subprocess.run(['kotlinc',str(t/'Test.kt'),'-include-runtime','-d',str(t/'test.jar')],check=True);subprocess.run(['java','-jar',str(t/'test.jar')],check=True)
