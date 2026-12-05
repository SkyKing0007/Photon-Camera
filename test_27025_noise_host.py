#!/usr/bin/env python3
from pathlib import Path
import subprocess, tempfile, shutil, sys, os
R=Path(__file__).resolve().parent
P=R/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/processor'
with tempfile.TemporaryDirectory() as td:
 t=Path(td);jar=t/'test.jar'
 subprocess.run(['kotlinc',str(P/'Iris27025BurstNoiseCalibration.kt'),str(R/'TestBurstNoise25.kt'),'-include-runtime','-d',str(jar)],check=True)
 subprocess.run(['java','-Xmx256m','-XX:MaxDirectMemorySize=256m','-jar',str(jar)],check=True)
 compiler=Path(shutil.which('kotlinc')).resolve().parent.parent/'lib/kotlin-compiler.jar'
 assert compiler.is_file(),compiler
 psi=t/'psi.jar';subprocess.run(['kotlinc','-cp',str(compiler),str(R/'Psi25.kt'),'-d',str(psi)],check=True)
 subprocess.run(['kotlin','-cp',str(psi)+os.pathsep+str(compiler),'Psi25Kt',str(P/'Iris27025BurstNoiseCalibration.kt'),str(P/'Iris26998GlesMgcRawSpatialStacker.kt')],check=True)
