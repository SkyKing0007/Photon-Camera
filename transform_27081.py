import pathlib,subprocess,sys
import tempfile,atexit
from restore_27081_patches import unpack
transport=tempfile.TemporaryDirectory(prefix='27081_verified_')
atexit.register(transport.cleanup)
forward,reverse=unpack(transport.name)
r=pathlib.Path(__file__).resolve().parent
t=pathlib.Path(sys.argv[1]).resolve()
subprocess.run(['git','init','-q',str(t)],check=True)
subprocess.run(['git','apply','--check','--whitespace=nowarn',str(forward)],cwd=t,check=True)
subprocess.run(['git','apply','--whitespace=nowarn',str(forward)],cwd=t,check=True)
