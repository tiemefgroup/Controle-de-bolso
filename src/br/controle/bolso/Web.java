package br.controle.bolso;

import java.io.*;
import java.net.*;
import java.security.MessageDigest;
import java.util.*;

/** Servidor local: entrega a página e recebe os comandos por WebSocket. */
final class Web implements Closeable {
    interface Sink { void state(byte[] m); void phone(boolean on); }

    private final ServerSocket srv;
    private final byte[] page;
    private final Sink sink;
    private volatile String status = "wait";
    private Socket cur;

    Web(int port, byte[] page, Sink sink) throws IOException {
        this.page = page;
        this.sink = sink;
        srv = new ServerSocket();
        srv.setReuseAddress(true);
        srv.bind(new InetSocketAddress(port));
        thread(() -> {
            while (!srv.isClosed()) try {
                Socket s = srv.accept();
                thread(() -> { try { serve(s); } catch (Exception e) { /* cliente saiu */ } finally { shut(s); } });
            } catch (IOException e) { /* fechando */ }
        });
    }

    private static void thread(Runnable r) { Thread t = new Thread(r); t.setDaemon(true); t.start(); }
    private static void shut(Socket s) { try { s.close(); } catch (IOException e) { /* já fechado */ } }

    void status(String s) {
        status = s;
        Socket c;
        synchronized (this) { c = cur; }
        if (c != null) thread(() -> { try { text(c, status); } catch (IOException e) { shut(c); } });
    }

    private void text(Socket s, String t) throws IOException {
        byte[] d = t.getBytes("UTF-8"), f = new byte[d.length + 2];
        f[0] = (byte) 0x81;
        f[1] = (byte) d.length;
        System.arraycopy(d, 0, f, 2, d.length);
        synchronized (s) { s.getOutputStream().write(f); }
    }

    private void serve(Socket s) throws Exception {
        s.setTcpNoDelay(true);
        s.setSoTimeout(4000);
        DataInputStream in = new DataInputStream(new BufferedInputStream(s.getInputStream()));
        String req = line(in), l;
        Map<String, String> h = new HashMap<>();
        for (int i = 0; i < 100 && !(l = line(in)).isEmpty(); i++) {
            int c = l.indexOf(':');
            if (c > 0) h.put(l.substring(0, c).trim().toLowerCase(Locale.ROOT), l.substring(c + 1).trim());
        }
        OutputStream out = s.getOutputStream();
        String host = h.get("host"), path = req.split(" ").length > 1 ? req.split(" ")[1] : "";
        // Só aceita acesso pelo endereço numérico, e só da própria página: outro site não controla a TV.
        boolean ok = host != null && host.matches("[0-9.]+(:\\d+)?");
        if (ok && path.equals("/ws") && h.containsKey("sec-websocket-key") && ("http://" + host).equals(h.get("origin"))) {
            String a = Adb.b64(MessageDigest.getInstance("SHA-1").digest(
                (h.get("sec-websocket-key") + "258EAFA5-E914-47DA-95CA-C5AB0DC85B11").getBytes("UTF-8")));
            out.write(("HTTP/1.1 101 Switching Protocols\r\nUpgrade: websocket\r\nConnection: Upgrade\r\nSec-WebSocket-Accept: " + a + "\r\n\r\n").getBytes("UTF-8"));
            Socket old;
            synchronized (this) { old = cur; cur = s; }
            if (old != null) shut(old);
            sink.phone(true);
            text(s, status);
            try { frames(s, in); } finally {
                boolean mine;
                synchronized (this) { mine = cur == s; if (mine) cur = null; }
                if (mine) { sink.state(Hid.NEUTRAL); sink.phone(false); }
            }
        } else {
            boolean home = ok && path.equals("/");
            byte[] b = home ? page : "Nada aqui".getBytes("UTF-8");
            out.write(("HTTP/1.1 " + (home ? "200 OK" : "404 Not Found") + "\r\nContent-Type: text/html; charset=utf-8\r\nCache-Control: no-store\r\nConnection: close\r\nContent-Length: " + b.length + "\r\n\r\n").getBytes("UTF-8"));
            out.write(b);
            out.flush();
        }
    }

    private void frames(Socket s, DataInputStream in) throws IOException {
        while (true) {
            int op = in.readUnsignedByte() & 15, n = in.readUnsignedByte();
            boolean masked = n > 127;
            n &= 127;
            if (!masked || n > 125) return;
            byte[] k = new byte[4], d = new byte[n];
            in.readFully(k);
            in.readFully(d);
            for (int i = 0; i < n; i++) d[i] ^= k[i & 3];
            if (op == 8) return;
            if (op == 2 && n == 8) synchronized (this) { if (cur == s) sink.state(d); else return; }
        }
    }

    private static String line(InputStream in) throws IOException {
        StringBuilder s = new StringBuilder();
        for (int c; (c = in.read()) != '\n'; ) {
            if (c < 0 || s.length() > 8000) throw new EOFException();
            if (c != '\r') s.append((char) c);
        }
        return s.toString();
    }

    @Override public void close() throws IOException { srv.close(); synchronized (this) { if (cur != null) shut(cur); } }
}
