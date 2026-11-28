import pathlib,subprocess,sys
R=pathlib.Path(__file__).resolve().parent
subprocess.run([sys.executable,'-S','test_27002_math.py'],cwd=R,check=True)
