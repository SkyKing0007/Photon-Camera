#!/usr/bin/env python3
# Same live host sharpening gate as 27014, adapted to the new 84-float Photo response.
# The original 27007 tests are still executed in the exact 27014 historical preflight.
from pathlib import Path
import subprocess,tempfile
R=Path(__file__).resolve().parent;K=R/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129'
with tempfile.TemporaryDirectory(prefix='27015-sharpen-') as d:
 t=Path(d);jar=t/'host.jar'
 subprocess.run(['kotlinc',*map(str,[K/'processor/PhotonSharpenTuning.kt',K/'raw/RawSharpeningDefaults.kt',K/'raw/MgcSharpenCurveBuilder.kt',K/'raw/GlesMgcSharpenShaders.kt',K/'raw/GlesMgcGuidedUpsampleShaders.kt',R/'host27015/SharpenHost.kt']),'-include-runtime','-d',str(jar)],check=True,cwd=R)
 subprocess.run(['java','-jar',str(jar),str(t/'shaders')],check=True,cwd=R)
