from pathlib import Path
import tempfile, subprocess,sys
R=Path(__file__).resolve().parent
P=R/'app/src/main/java/com/particlesdevs/photoncamera/processing/experimentc'
with tempfile.TemporaryDirectory() as d:
 subprocess.run(['javac','-d',d,str(P/'Iris27020CAuxiliaryPolicy.java'),str(P/'Iris27020CAuxiliaryRendezvous.java'),str(R/'host27024/Iris27020CAuxiliaryPolicyTest.java'),str(R/'host27024/Iris27020RendezvousTest.java')],check=True)
 for n in ('Iris27020CAuxiliaryPolicyTest','Iris27020RendezvousTest'):subprocess.run(['java','-cp',d,n],check=True)

with tempfile.TemporaryDirectory() as d:
 jar=Path(d)/'admission.jar'
 subprocess.run(['kotlinc',str(R/'host27024/AdmissionTest.kt'),*[str(R/p) for p in (R/'27024_SHADER_KOTLIN_FILES.txt').read_text().splitlines()],'-include-runtime','-d',str(jar)],check=True)
 subprocess.run(['java','-jar',str(jar)],check=True)

with tempfile.TemporaryDirectory() as d:
 p=R/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/processor'
 jar=Path(d)/'calibration.jar'
 subprocess.run(['kotlinc',str(R/'host27024/TestCalibration24.kt'),*[str(p/(n+'.kt')) for n in ('Iris27023RawCalibration','Iris27024NoiseSupport','MgcSabreMergedNoiseModel','PhotonSensorSizeGroup')],'-include-runtime','-d',str(jar)],check=True)
 subprocess.run(['java','-jar',str(jar)],check=True)
with tempfile.TemporaryDirectory() as d:
 p=R/'app/src/main/java/com/hinnka/mycamera/processor/experimentc/original129/raw'
 jar=Path(d)/'chroma.jar'
 subprocess.run(['kotlinc',str(R/'host27024/ChromaStub.kt'),str(R/'host27024/TestChroma24.kt'),str(p/'MgcChromaNoiseModel.kt'),'-include-runtime','-d',str(jar)],check=True)
 subprocess.run(['java','-jar',str(jar)],check=True)
