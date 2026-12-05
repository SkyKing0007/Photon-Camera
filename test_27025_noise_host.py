#!/usr/bin/env python3
"""Compile and run actual production RAW calibration using the public Kotlin CLI.
Full Android project syntax and type checking remain mandatory in Gradle.
No private compiler/IDE environments (V1/V2 runner regressions).
"""
from pathlib import Path
import subprocess, tempfile
R=Path(__file__).resolve().parent
P=R/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/processor'
with tempfile.TemporaryDirectory() as td:
 t=Path(td);jar=t/'test.jar'
 subprocess.run(['kotlinc','-version'],check=True)
 subprocess.run(['kotlinc',str(P/'Iris27025BurstNoiseCalibration.kt'),str(R/'TestBurstNoise25.kt'),'-include-runtime','-d',str(jar)],check=True)
 subprocess.run(['java','-Xmx256m','-XX:MaxDirectMemorySize=256m','-jar',str(jar)],check=True)
