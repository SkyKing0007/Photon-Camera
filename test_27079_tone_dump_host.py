#!/usr/bin/env python3
# Former compact/tone-specific fixtures superseded by full-raster and session/ZIP integrity tests.
from pathlib import Path
import subprocess,sys,tempfile
R=Path(__file__).resolve().parent;T=R/'27070_diagnostic_tests';source=next((R/'app/src/main/java').rglob('Iris27070SessionGate.kt'))
with tempfile.TemporaryDirectory() as td:
 j=Path(td)/'gate.jar';subprocess.run(['kotlinc',str(source),str(T/'TestSessionGate.kt'),'-include-runtime','-d',str(j)],check=True);subprocess.run(['java','-jar',str(j)],check=True)
for n in ('test_stage_27070.py','test_archive_27070.py'):subprocess.run([sys.executable,str(T/n),str(R)],check=True)
