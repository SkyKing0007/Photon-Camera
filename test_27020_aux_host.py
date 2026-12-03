from pathlib import Path
import tempfile, subprocess,sys
R=Path(__file__).resolve().parent
P=R/'app/src/main/java/com/particlesdevs/photoncamera/processing/experimentc'
with tempfile.TemporaryDirectory() as d:
 subprocess.run(['javac','-d',d,str(P/'Iris27020CAuxiliaryPolicy.java'),str(P/'Iris27020CAuxiliaryRendezvous.java'),str(R/'host27020/Iris27020CAuxiliaryPolicyTest.java'),str(R/'host27020/Iris27020RendezvousTest.java')],check=True)
 for n in ('Iris27020CAuxiliaryPolicyTest','Iris27020RendezvousTest'):subprocess.run(['java','-cp',d,n],check=True)
