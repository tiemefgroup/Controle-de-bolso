import socket,time,os
s=socket.create_connection(('127.0.0.1',8080))
s.sendall(b'GET /ws HTTP/1.1\r\nHost: 127.0.0.1:8080\r\nOrigin: http://127.0.0.1:8080\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Version: 13\r\nSec-WebSocket-Key: dGhlIHNhbXBsZSBub25jZQ==\r\n\r\n')
time.sleep(1);print(s.recv(999))
def f(b,x=0,rt=0):
    d=bytes([b>>8,b&255,x,0,0,0,0,rt]);k=os.urandom(4)
    s.sendall(b'\x82\x88'+k+bytes(c^k[i&3] for i,c in enumerate(d)));time.sleep(.3)
f(1);f(0);f(0,100);f(0);f(1<<10);f(0);f(0,0,255);f(0)
