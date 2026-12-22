import socket,struct,base64,os,json
from cryptography.hazmat.primitives.asymmetric import rsa,padding,utils
from cryptography.hazmat.primitives import hashes
s=socket.socket();s.setsockopt(1,2,1);s.bind(('127.0.0.1',15555));s.listen(1);c,_=s.accept();f=c.makefile('rb')
def rd():
    h=struct.unpack('<6I',f.read(24));d=f.read(h[3]);assert h[4]==sum(d) and h[5]==h[0]^0xffffffff;return h[0].to_bytes(4,'little'),h[1],h[2],d
def wr(n,a,b,d=b''):
    i=int.from_bytes(n,'little');c.sendall(struct.pack('<6I',i,a,b,len(d),sum(d),i^0xffffffff)+d)
assert rd()[0]==b'CNXN';t=os.urandom(20);wr(b'AUTH',1,0,t);sig=rd();assert sig[1]==2;wr(b'AUTH',1,0,t);pk=rd();assert pk[1]==3
raw=base64.b64decode(pk[3].split(b' ')[0]);assert len(raw)==524
w,n0=struct.unpack('<2I',raw[:8]);n=int.from_bytes(raw[8:264],'little');rr=int.from_bytes(raw[264:520],'little');e=struct.unpack('<I',raw[520:])[0]
assert w==64 and rr==pow(2,4096,n) and (n0*n+1)%2**32==0
rsa.RSAPublicNumbers(e,n).public_key().verify(sig[3],t,padding.PKCS1v15(),utils.Prehashed(hashes.SHA1()));print('chave e assinatura ok',flush=True)
wr(b'CNXN',0x01000000,4096,b'device::\0');o=rd();print(o[0],o[3],flush=True);wr(b'OKAY',7,1)
while 1:
    m=rd();wr(b'OKAY',7,1)
    for l in m[3].decode().splitlines():
        j=json.loads(l);print(j['command'],j.get('report',''),flush=True)
