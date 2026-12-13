from pathlib import Path
import tempfile, hashlib, subprocess
R=Path(__file__).resolve().parent
core=R/'app/src/main/java/com/hinnka/mycamera/processor/Iris27064DngDumpCore.kt'
with tempfile.TemporaryDirectory(prefix='27064-dng-host-') as td:
 t=Path(td);inputs=t/'inputs';inputs.mkdir()
 for i in range(2):
  d=inputs/str(i);d.mkdir(); rows=[]
  for j in range(8):
   name=f'RAW_{j}.raw16'; data=bytes((k*17+j*31+i*53)%256 for k in range(4096));(d/name).write_bytes(data);rows.append(name+'\t'+hashlib.sha256(data).hexdigest())
  (d/'manifest.tsv').write_text('\n'.join(rows)+'\n')
 for n,args in [('TestDngCore.kt',[str(inputs),str(t/'stage')]),('TestDngRecovery.kt',[str(t/'recovery')])]:
  jar=t/(n+'.jar');subprocess.run(['kotlinc',str(core),str(R/n),'-include-runtime','-d',str(jar)],check=True);subprocess.run(['java','-jar',str(jar),*args],check=True)
print('PASS native DNG staging and lifecycle host regression (synthetic fixtures; device still required)')
