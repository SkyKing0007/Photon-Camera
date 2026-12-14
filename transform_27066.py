import pathlib,sys,subprocess
R=pathlib.Path(__file__).resolve().parent
root=pathlib.Path(sys.argv[1]).resolve()
subprocess.run(['git','init','-q',str(root)],check=True)
for args in (['--check'],[]):subprocess.run(['git','apply','--whitespace=nowarn',*args,str(R/'27066_FORWARD_FULLINDEX.patch')],cwd=root,check=True)
