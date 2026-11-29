#!/usr/bin/env python3
from pathlib import Path
import tempfile,subprocess
R=Path(__file__).resolve().parent
K=R/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129'
N=R/'app/src/main/cpp/iris26985c_lkr2420/tools/lkr-lite/src/main/cpp'
def run(*cmd):subprocess.run(list(map(str,cmd)),check=True)
with tempfile.TemporaryDirectory() as td:
 t=Path(td);jar=t/'host.jar'
 run('kotlinc',K/'processor/PhotonSharpenTuning.kt',K/'raw/RawSharpeningDefaults.kt',K/'raw/MgcSharpenCurveBuilder.kt',R/'MgcSharpenCurveBuilder27006.kt',R/'Test27007.kt','-include-runtime','-d',jar)
 run('java','-jar',jar)
 run('g++','-std=c++17','-O2','-ffunction-sections','-fdata-sections','-Wl,--gc-sections','-I'+str(N),'-I'+str(N.parents[3]/'sr-pipeline/src/main/cpp'),R/'test_seed_prior.cpp',N/'lkrl_host.cpp','-o',t/'prior');run(t/'prior')
