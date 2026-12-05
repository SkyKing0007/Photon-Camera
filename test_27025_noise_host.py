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
 # Only the standalone PSI verifier uses these internal compiler APIs. Kotlin 2.4.21
 # (Actions ubuntu24/20261129.29) requires both explicit opt-ins; never apply them
 # to production Kotlin or suppress any compiler/PSI errors.
 optins=['-opt-in=org.jetbrains.kotlin.CoreEnvironmentDeprecation',
         '-opt-in=org.jetbrains.kotlin.config.CompilerConfiguration.Internals']
 subprocess.run(['kotlinc','-version'],check=True)
 psi=t/'psi.jar';subprocess.run(['kotlinc',*optins,'-cp',str(compiler),str(R/'Psi25.kt'),'-d',str(psi)],check=True)
 subprocess.run(['kotlin','-cp',str(psi)+os.pathsep+str(compiler),'Psi25Kt',str(P/'Iris27025BurstNoiseCalibration.kt'),str(P/'Iris26998GlesMgcRawSpatialStacker.kt')],check=True)
 # Prove the checker still rejects malformed Kotlin under this exact compiler.
 bad=t/'InvalidPsi25.kt';bad.write_text('fun broken( {\n')
 invalid=subprocess.run(['kotlin','-cp',str(psi)+os.pathsep+str(compiler),'Psi25Kt',str(bad)],capture_output=True,text=True)
 assert invalid.returncode!=0 and 'Expecting' in invalid.stderr and 'Psi25Kt.main' in invalid.stderr, invalid.stdout+invalid.stderr
 print('PASS Kotlin PSI malformed-source rejection (no syntax-check bypass)')
