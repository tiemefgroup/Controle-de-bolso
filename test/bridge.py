# O emulador não expõe adbd por TCP dentro do Android. Esta ponte recebe a conexão do app
# e abre o mesmo serviço ("exec:hid -") no adbd real, com "adb exec-in".
import socket,struct,subprocess
s=socket.socket();s.setsockopt(socket.SOL_SOCKET,socket.SO_REUSEADDR,1);s.bind(('127.0.0.1',15555));s.listen(5)
def wr(c,n,a,b,d=b''):
    i=int.from_bytes(n,'little');c.sendall(struct.pack('<6I',i,a,b,len(d),sum(d),i^0xffffffff)+d)
while 1:
    c,_=s.accept();f=c.makefile('rb');p=None
    try:
        while 1:
            h=struct.unpack('<6I',f.read(24));d=f.read(h[3]);n=h[0].to_bytes(4,'little')
            if n==b'CNXN':wr(c,b'CNXN',0x01000000,4096,b'device::\0')
            elif n==b'OPEN':
                cmd=d.rstrip(b'\0').decode();print('open',cmd,flush=True);assert cmd.startswith('exec:')
                p=subprocess.Popen(['adb','exec-in',cmd[5:]],stdin=subprocess.PIPE);wr(c,b'OKAY',7,1)
            elif n==b'WRTE':
                p.stdin.write(d);p.stdin.flush();print(d.decode()[:120],flush=True);wr(c,b'OKAY',7,1)
    except Exception as e:print('fim',repr(e),flush=True)
    if p:p.stdin.close()
