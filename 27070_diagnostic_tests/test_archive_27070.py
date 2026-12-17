#!/usr/bin/env python3
import pathlib,sys,subprocess,tempfile,hashlib,json,zipfile,copy
ROOT=pathlib.Path(sys.argv[1]);here=pathlib.Path(__file__).resolve().parent
sys.path.insert(0,str(here.parent));from verify_dump_27070 import verify,verify_dng
rawroot=ROOT/'app/src/main/java';source=lambda name:next(rawroot.rglob(name))
def sha(b):return hashlib.sha256(b).hexdigest()
with tempfile.TemporaryDirectory() as td:
 t=pathlib.Path(td);fixture=t/'fixture';jar=t/'codec.jar'
 subprocess.run(['kotlinc',str(source('Iris27070LosslessDng.kt')),str(source('TiffFields.kt')),str(here/'TestDng.kt'),'-nowarn','-include-runtime','-d',str(jar)],check=True)
 subprocess.run(['java','-jar',str(jar),str(fixture),'128','70'],check=True)
 cid='27070-1-00000000-0000-0000-0000-000000000001';raw=(fixture/'raw.bin').read_bytes();dng=(fixture/'test.dng').read_bytes();a=b'full resolution fixture';b=b'other stage';log=json.dumps({'captureId':cid}).encode();jpg=b'output witness fixture'
 witness={'captureId':cid,'name':'raw_00_NORMAL_1.dng','reference':True,'role':'NORMAL','frameNumber':1,'timestampNs':10,'width':128,'height':70,'exposureNs':10000000,'iso':100,'white':65535,'cfa':0,'rawSha256':sha(raw)}
 manifest={'schema':27070,'captureId':cid,'raw':[witness],'normalCaptured':1,'auxDeliveredToSpool':0,'pipelineEntries':[{'name':'0001_a.bin','offset':0,'length':len(a),'sha256':sha(a)},{'name':'0002_alias.bin','aliasOf':'0001_a.bin','offset':0,'length':len(a),'sha256':sha(a)},{'name':'0003_b.bin','offset':len(a),'length':len(b),'sha256':sha(b)}],'pipelineBytes':len(a+b),'diagnosticsSha256':sha(log),'outputSha256':sha(jpg),'fullReplayCertified':False}
 entries={witness['name']:dng,'pipeline.bin':a+b,'diagnostics.txt':log,'output.jpg':jpg}
 def write(m,e,duplicate=False):
  z=t/'archive.zip'
  with zipfile.ZipFile(z,'w',zipfile.ZIP_DEFLATED) as out:
   out.writestr('replay.json',json.dumps(m));[out.writestr(n,v) for n,v in e.items()]
   if duplicate:out.writestr('output.jpg',jpg)
  return z
 z=write(manifest,entries);verify(z,t/'replay');assert (t/'replay'/'0001_a.bin').read_bytes()==(t/'replay'/'0002_alias.bin').read_bytes()==a
 negatives=[]
 def corrupt(label,m=None,e=None,duplicate=False):
  try:verify(write(m or manifest,e or entries,duplicate))
  except (AssertionError,KeyError,ValueError,struct.error,zipfile.BadZipFile,IndexError):negatives.append(label)
  else:raise AssertionError('accepted '+label)
 import struct
 m=copy.deepcopy(manifest);m['raw'][0]['captureId']='other';corrupt('stale RAW owner',m)
 m=copy.deepcopy(manifest);m['raw'][0]['timestampNs']=9;corrupt('stale sensor timestamp',m)
 m=copy.deepcopy(manifest);m['raw'][0]['frameNumber']=2;corrupt('wrong DNG frame',m)
 m=copy.deepcopy(manifest);m['raw'][0]['rawSha256']='0'*64;corrupt('wrong decoded RAW hash',m)
 m=copy.deepcopy(manifest);m['raw'][0]['exposureNs']+=1;corrupt('wrong DNG exposure',m)
 m=copy.deepcopy(manifest);m['raw'][0]['reference']=False;corrupt('missing selected reference',m)
 m=copy.deepcopy(manifest);m['auxDeliveredToSpool']=1;corrupt('missing auxiliary',m)
 m=copy.deepcopy(manifest);m['pipelineEntries'][1]['offset']=1;corrupt('invalid alias',m)
 m=copy.deepcopy(manifest);m['pipelineEntries'][2]['offset']+=1;corrupt('wrong offset',m)
 e=entries.copy();e['pipeline.bin']=b+a;corrupt('mixed pipeline bytes',e=e)
 e=entries.copy();e['output.jpg']=b'previous jpeg';corrupt('stale JPEG',e=e)
 e=entries.copy();e['diagnostics.txt']=b'{"captureId":"previous"}';corrupt('stale log',e=e)
 e=entries.copy();e.pop(witness['name']);corrupt('missing DNG',e=e)
 e=entries.copy();e['old.raw']=b'old';corrupt('extra previous data',e=e)
 e=entries.copy();e[witness['name']]=(fixture/'bad.dng').read_bytes();corrupt('corrupt DNG payload',e=e)
 corrupt('duplicate ZIP entry',duplicate=True)
 # Same existing archive regression, now also exercise the new lightweight ZIP format.
 light=copy.deepcopy(manifest)
 for i,record in enumerate(light['pipelineEntries']):record['layout']='UTF-8' if i<2 else 'GL ROI 128x70'
 q={'schema':1,'captureId':cid,'includedSettings':['0001_a.bin','0002_alias.bin'],'omittedStages':['0003_b.bin'],'renderingCertified':False}
 small={k:v for k,v in entries.items() if k!='pipeline.bin'};small.update({'settings/0001_a.bin':a,'settings/0002_alias.bin':a,'lightweight.json':json.dumps(q).encode()})
 z=write(light,small);verify(z,t/'light');assert (t/'light'/'settings'/'0002_alias.bin').read_bytes()==a and not (t/'light'/'pipeline.bin').exists()
 e=small.copy();e['settings/0001_a.bin']=b'wrong capture';corrupt('stale lightweight setting',light,e)
 e=small.copy();e.pop('settings/0002_alias.bin');corrupt('missing lightweight setting',light,e)
 e=small.copy();e['pipeline.bin']=a+b;corrupt('unexpected full stream',light,e)
 qbad=copy.deepcopy(q);qbad['captureId']='previous';e=small.copy();e['lightweight.json']=json.dumps(qbad).encode();corrupt('stale lightweight owner',light,e)
 qbad=copy.deepcopy(q);qbad['includedSettings'].remove('0002_alias.bin');qbad['omittedStages'].append('0002_alias.bin');e=small.copy();e.pop('settings/0002_alias.bin');e['lightweight.json']=json.dumps(qbad).encode();corrupt('required setting omitted',light,e)
 print('PASS archive reader: '+str(len(negatives))+' negative cases; '+', '.join(negatives))
