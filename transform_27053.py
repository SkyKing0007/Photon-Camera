from pathlib import Path
import subprocess,sys
R=Path(__file__).resolve().parent
T=Path(sys.argv[1]).resolve()
subprocess.run(['git','init','-q',str(T)],check=True)
for opts in (['--check'],[]):subprocess.run(['git','apply','--whitespace=nowarn',*opts,str(R/'27053_FORWARD_FULLINDEX.patch')],cwd=T,check=True)
