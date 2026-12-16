#!/usr/bin/env python3
"""Verify and unpack one Iris 27070 archive. Full sensor-sample validation uses an independent
TIFF/SOF3 parser or an optional pinned native strip decoder. This is not rendering parity."""
import argparse, hashlib, json, pathlib, zipfile, shutil, struct, re, tempfile, subprocess, array, sys

def digest(f,n=None,out=None):
 h=hashlib.sha256();remain=n
 while remain is None or remain>0:
  b=f.read(1024*1024 if remain is None else min(remain,1024*1024))
  if not b:
   assert remain is None or remain==0,'short data';break
  h.update(b)
  if out:out.write(b)
  if remain is not None:remain-=len(b)
 return h.hexdigest()
def leaf(s):
 assert isinstance(s,str) and pathlib.PurePath(s).name==s and s not in ('','.','..') and '/' not in s and '\\' not in s
 return s

def dng_tags(f,offset):
 f.seek(offset);n=struct.unpack('<H',f.read(2))[0];assert 1<=n<=256
 fields={}
 for _ in range(n):
  tag,typ,count,inline=struct.unpack('<HHI4s',f.read(12));assert tag not in fields
  unit={1:1,2:1,3:2,4:4,5:8,7:1,9:4,10:8,11:4,12:8}[typ];size=unit*count;assert 0<size<=16*1024*1024
  if size>4:
   pos=f.tell();f.seek(struct.unpack('<I',inline)[0]);data=f.read(size);f.seek(pos)
  else:data=inline[:size]
  assert len(data)==size;fields[tag]=(typ,count,data)
 return fields

def numbers(tags,tag):
 typ,count,data=tags[tag];return struct.unpack('<'+{1:'B',3:'H',4:'I'}[typ]*count,data)

def decode_strip(j,w,h):
 # Independent generic canonical Huffman construction and predictor-1 decoder.
 assert j[:2]==b'\xff\xd8';pos=2;tables={};shape=None;scan=None
 while pos<len(j):
  assert j[pos]==255;marker=j[pos+1];pos+=2
  length=int.from_bytes(j[pos:pos+2],'big');data=j[pos+2:pos+length];pos+=length
  if marker==0xc4:
   p=0
   while p<len(data):
    table=data[p];counts=data[p+1:p+17];p+=17;codes={};code=0
    for depth,count in enumerate(counts,1):
     for _ in range(count):codes[depth,code]=data[p];p+=1;code+=1
     code*=2
    tables[table]=codes
  elif marker==0xc3:
   precision,height,width,components=struct.unpack('>BHHB',data[:6]);assert (precision,height,width,components)==(16,h,w,1);shape=(width,height)
  elif marker==0xda:
   assert data[0]==1 and data[-3:]==b'\x01\x00\x00';scan=data[2]>>4;break
 assert shape and scan in tables and j[-2:]==b'\xff\xd9';table=tables[scan];acc=0;bits=0
 def take(n):
  nonlocal pos,acc,bits
  while bits<n:
   x=j[pos];pos+=1
   if x==255:assert j[pos]==0;pos+=1
   acc=(acc<<8)|x;bits+=8
  bits-=n;v=acc>>bits;acc&=(1<<bits)-1;return v
 samples=array.array('H');first=32768;left=32768
 for y in range(h):
  for x in range(w):
   code=0
   for length in range(1,17):
    code=(code<<1)|take(1);cat=table.get((length,code))
    if cat is not None:break
   else:raise ValueError('invalid Huffman symbol')
   assert 0<=cat<=16
   if cat==0:delta=0
   elif cat==16:delta=-32768
   else:
    delta=take(cat)
    if delta<(1<<(cat-1)):delta-=((1<<cat)-1)
   value=((first if x==0 else left)+delta)&65535
   samples.append(value);left=value
   if x==0:first=value
 assert pos==len(j)-2 and (bits==0 or acc==(1<<bits)-1),'unexpected entropy tail'
 if sys.byteorder!='little':samples.byteswap()
 return samples.tobytes()

def verify_dng(file,witness,decoder=None):
 with file.open('rb') as f:
  magic,version,offset=struct.unpack('<2sHI',f.read(8));assert magic==b'II' and version==42
  tags=dng_tags(f,offset);w,h=witness['width'],witness['height']
  for tag,value in ((256,w),(257,h),(258,16),(259,7),(262,32803),(277,1)):assert numbers(tags,tag)==(value,),tag
  assert numbers(tags,33421)==(2,2);phase=((0,1,1,2),(1,0,2,1),(1,2,0,1),(2,1,1,0))[witness['cfa']];assert numbers(tags,33422)==phase
  assert numbers(tags,50717)==(witness['white'],)
  desc=tags[270][2].rstrip(b'\0').decode();assert desc==f"capture={witness['captureId']} role={witness['role']} frame={witness['frameNumber']} timestamp={witness['timestampNs']}"
  exif=dng_tags(f,numbers(tags,34665)[0]);n,d=struct.unpack('<II',exif[33434][2]);assert n*1_000_000_000==witness['exposureNs']*d
  assert numbers(exif,34855)==(min(65535,witness['iso']),)
  rows=numbers(tags,278)[0];offs=numbers(tags,273);lens=numbers(tags,279);assert rows>0 and len(offs)==len(lens)==(h+rows-1)//rows
  sha=hashlib.sha256();last=8
  with tempfile.TemporaryDirectory() as t:
   p=pathlib.Path(t)
   for i,(start,size) in enumerate(zip(offs,lens)):
    height=min(rows,h-i*rows);assert last<=start and size>0 and start+size<=offset;last=start+size
    f.seek(start);j=f.read(size);assert len(j)==size
    if decoder:
     (p/'strip.jpg').write_bytes(j);subprocess.run([str(decoder),str(p/'strip.jpg'),str(p/'strip.raw')],check=True);raw=(p/'strip.raw').read_bytes()
    else:raw=decode_strip(j,w,height)
    assert len(raw)==w*height*2;sha.update(raw)
  assert sha.hexdigest()==witness['rawSha256'],'decoded RAW sample hash mismatch'

def verify(archive,extract=None,decoder=None,metadata_only=False):
 with zipfile.ZipFile(archive) as z, tempfile.TemporaryDirectory() as td:
  names=z.namelist();assert len(names)==len(set(names))
  m=json.loads(z.read('replay.json'));assert m['schema']==27070
  cid=m['captureId'];assert re.fullmatch(r'27070-[0-9]+-[0-9a-f-]{36}',cid)
  r=m['raw'];assert 1<=len(r)<=8 and sum(x['reference'] for x in r)==1
  assert all(x['role']=='NORMAL' for x in r if x['reference'])
  normals=sum(x['role']=='NORMAL' for x in r);assert normals==min(3,m['normalCaptured']) and normals>=1 and len(r)-normals==m['auxDeliveredToSpool']<=5
  assert len({x['timestampNs'] for x in r})==len(r) and len({x['frameNumber'] for x in r})==len(r) and all(x['captureId']==cid for x in r)
  base={leaf(x['name']) for x in r}|{'replay.json','diagnostics.txt','output.jpg'}
  light='lightweight.json' in names
  if light:
   q=json.loads(z.read('lightweight.json'));assert q['schema']==1 and q['captureId']==cid and q['renderingCertified'] is False
   assert m['fullReplayCertified'] is False
   included=q['includedSettings'];omitted=q['omittedStages'];assert len(set(included))==len(included) and len(set(omitted))==len(omitted) and not set(included)&set(omitted)
   assert set(names)==base|{'lightweight.json'}|{'settings/'+leaf(n) for n in included}
  else:assert set(names)==base|{'pipeline.bin'} and len(names)==len(r)+4
  assert json.loads(z.read('diagnostics.txt'))['captureId']==cid
  for n,k in [('output.jpg','outputSha256'),('diagnostics.txt','diagnosticsSha256')]:
   with z.open(n) as f:assert digest(f)==m[k]
  for x in r:
   p=pathlib.Path(td)/leaf(x['name'])
   with z.open(x['name']) as src,p.open('xb') as out:shutil.copyfileobj(src,out,1024*1024)
   if not metadata_only:verify_dng(p,x,decoder)
   p.unlink()
  if extract:extract.mkdir(parents=True,exist_ok=False)
  if light:
   off=0;seen=set();canonical={};selected=set()
   for e in m['pipelineEntries']:
    name=leaf(e['name']);assert name not in seen;seen.add(name);spec=(e['offset'],e['length'],e['sha256']);assert spec[1]>=0 and re.fullmatch('[0-9a-f]{64}',spec[2])
    if 'aliasOf' in e:assert canonical[leaf(e['aliasOf'])]==spec
    else:
     assert spec[0]==off;off+=spec[1];canonical[name]=spec
    layout=e.get('layout','');keep=name.endswith('_replay_gain_footprint27074.bin') or layout=='UTF-8' or (spec[1]<=262144 and not layout.startswith(('GL ROI','ARGB8888','bitmap','original file bytes')))
    if keep:
     selected.add(name);entry='settings/'+name;assert z.getinfo(entry).file_size==spec[1]
     with z.open(entry) as f:
      if extract:
       (extract/'settings').mkdir(exist_ok=True)
       with (extract/'settings'/name).open('xb') as out:h=digest(f,None,out)
      else:h=digest(f)
     assert h==spec[2],name
   assert off==m['pipelineBytes'] and off>0 and selected==set(included) and seen-selected==set(omitted)
  else:
   with z.open('pipeline.bin') as f:
    off=0;seen=set();canonical={}
    for e in m['pipelineEntries']:
     name=leaf(e['name']);assert name not in seen;seen.add(name);spec=(e['offset'],e['length'],e['sha256']);assert spec[1]>=0
     if 'aliasOf' in e:
      origin=leaf(e['aliasOf']);assert canonical[origin]==spec
      if extract:shutil.copyfile(extract/origin,extract/name)
      continue
     assert spec[0]==off
     if extract:
      with (extract/name).open('xb') as out:h=digest(f,spec[1],out)
     else:h=digest(f,spec[1])
     assert h==spec[2],name;off+=spec[1];canonical[name]=spec
    assert off==m['pipelineBytes'] and off>0 and not f.read(1)
  if extract:
   for n in names:
    if n=='pipeline.bin' or n.startswith('settings/'):continue
    with z.open(n) as f,(extract/leaf(n)).open('xb') as out:shutil.copyfileobj(f,out,1024*1024)
  assert z.testzip() is None
  print('PASS archive membership, capture identity, CRC, stage offsets/aliases and retained SHA-256:',cid,'lightweight:',light)
  print('RAW sample verification:',not metadata_only,'rendering parity certified:',m.get('fullReplayCertified',False),'missing stages:',m.get('missingRequiredStages',[]))
  return m
if __name__=='__main__':
 p=argparse.ArgumentParser();p.add_argument('archive',type=pathlib.Path);p.add_argument('--extract',type=pathlib.Path);p.add_argument('--decoder',type=lambda x:pathlib.Path(x).resolve());p.add_argument('--metadata-only',action='store_true');a=p.parse_args()
 verify(a.archive,a.extract,a.decoder,a.metadata_only)
