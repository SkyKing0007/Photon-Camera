import pathlib,subprocess,sys
r=pathlib.Path(__file__).resolve().parent
t=pathlib.Path(sys.argv[1]).resolve()
subprocess.run(['git','init','-q',str(t)],check=True)
subprocess.run(['git','apply','--check','--whitespace=nowarn',str(r/'27076_FORWARD_FULLINDEX.patch')],cwd=t,check=True)
subprocess.run(['git','apply','--whitespace=nowarn',str(r/'27076_FORWARD_FULLINDEX.patch')],cwd=t,check=True)
