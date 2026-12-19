import struct,zipfile,sys,pathlib
for apk in sys.argv[1:]:
 z=zipfile.ZipFile(apk)
 d=z.read('classes.dex')
 print(apk,pathlib.Path(apk).stat().st_size,'preview',sum(i.compress_size for i in z.infolist() if 'preview/' in i.filename),'dex',len(d),'packed',z.getinfo('classes.dex').compress_size)
 def read(off):
  return struct.unpack_from('<I',d,off)[0]
 def uleb(off):
  n=bits=0
  while True:
   b=d[off];off+=1
   n+=(b&127)<<bits
   if b<128:return n,off
   bits+=7
 m=f=0
 for i in range(read(96)):
  off=read(read(100)+32*i+24)
  if off:
   for j in range(4):
    n,off=uleb(off)
    if j<2:f+=n
    else:m+=n
 print('class',read(96),'impl methods',m,'declared fields',f,'method refs',read(88))
