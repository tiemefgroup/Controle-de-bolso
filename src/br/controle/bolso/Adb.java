package br.controle.bolso;

import java.io.*;
import java.math.BigInteger;
import java.net.*;
import java.nio.*;
import java.security.*;
import java.security.interfaces.*;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.ArrayDeque;
import javax.crypto.Cipher;

/** Cliente ADB mínimo: conecta na própria TV e mantém o comando "hid" aberto. */
final class Adb implements Closeable {
    interface Status { void set(String code); }

    private static final int CNXN = 0x4e584e43, AUTH = 0x48545541, OPEN = 0x4e45504f, OKAY = 0x59414b4f,
        WRTE = 0x45545257, CLSE = 0x45534c43, MAX = 4096;
    private static final byte[] SHA1 = {0x30,0x21,0x30,0x09,0x06,0x05,0x2b,0x0e,0x03,0x02,0x1a,0x05,0x00,0x04,0x14};

    private final Socket sock = new Socket();
    private final ArrayDeque<byte[]> queue = new ArrayDeque<>();
    private final KeyPair key;
    private OutputStream out;
    private int remote;
    private boolean ready;
    final StringBuilder log = new StringBuilder();

    Adb(KeyPair key) { this.key = key; }

    /** Bloqueia enquanto o controle existir. status: "perm" (esperando aceite) e "ok". */
    void run(int port, Status status) throws Exception {
        sock.connect(new InetSocketAddress("127.0.0.1", port), 3000);
        sock.setTcpNoDelay(true);
        sock.setSoTimeout(10000);
        out = sock.getOutputStream();
        DataInputStream in = new DataInputStream(new BufferedInputStream(sock.getInputStream()));
        send(CNXN, 0x01000000, MAX, "host::controle\0".getBytes("UTF-8"));
        boolean signed = false;
        while (true) {
            byte[] h = new byte[24];
            in.readFully(h);
            ByteBuffer b = ByteBuffer.wrap(h).order(ByteOrder.LITTLE_ENDIAN);
            int cmd = b.getInt(), a0 = b.getInt(), a1 = b.getInt(), len = b.getInt();
            if (len < 0 || len > 1 << 20) throw new IOException("pacote inválido");
            byte[] data = new byte[len];
            in.readFully(data);
            if (cmd == AUTH && a0 == 1) {
                if (!signed) {
                    signed = true;
                    Cipher c = Cipher.getInstance("RSA/ECB/PKCS1Padding");
                    c.init(Cipher.ENCRYPT_MODE, key.getPrivate());
                    c.update(SHA1);
                    send(AUTH, 2, 0, c.doFinal(data));
                } else {
                    status.set("perm");
                    sock.setSoTimeout(0);
                    send(AUTH, 3, 0, publicKey((RSAPublicKey) key.getPublic()));
                }
            } else if (cmd == CNXN) {
                sock.setSoTimeout(0);
                send(OPEN, 1, 0, "exec:hid -\0".getBytes("UTF-8"));
            } else if (cmd == OKAY) {
                boolean first;
                synchronized (this) {
                    first = remote == 0;
                    remote = a0;
                    ready = true;
                    if (first) queue.addFirst(Hid.register().getBytes("UTF-8"));
                    flush();
                }
                if (first) status.set("ok");
            } else if (cmd == WRTE) {
                if (log.length() < 2000) log.append(new String(data, "UTF-8"));
                send(OKAY, 1, a0, new byte[0]);
            } else if (cmd == CLSE) {
                throw new IOException("comando hid encerrou: " + log);
            }
        }
    }

    private byte[] lastMsg = Hid.NEUTRAL;

    /** Mantém toda mudança de botão na fila; movimentos do analógico só guardam o mais recente. */
    synchronized void state(byte[] m) throws IOException {
        if (java.util.Arrays.equals(m, lastMsg)) return;
        boolean same = m[0] == lastMsg[0] && m[1] == lastMsg[1] && m[6] == lastMsg[6] && m[7] == lastMsg[7];
        lastMsg = m.clone();
        if (remote == 0) return;
        if (same && !axisQueued.isEmpty() && axisQueued.peekLast() == queue.peekLast() && !queue.isEmpty()) {
            queue.pollLast();
            axisQueued.pollLast();
        }
        byte[] r = Hid.report(m).getBytes("UTF-8");
        queue.add(r);
        if (same) axisQueued.add(r);
        flush();
    }
    private final ArrayDeque<byte[]> axisQueued = new ArrayDeque<>();

    private void flush() throws IOException {
        if (!ready || queue.isEmpty()) return;
        ByteArrayOutputStream b = new ByteArrayOutputStream();
        while (!queue.isEmpty() && b.size() + queue.peek().length <= MAX) b.write(queue.poll());
        axisQueued.clear();
        ready = false;
        send(WRTE, 1, remote, b.toByteArray());
    }

    private synchronized void send(int cmd, int a0, int a1, byte[] d) throws IOException {
        int sum = 0;
        for (byte x : d) sum += x & 255;
        ByteBuffer b = ByteBuffer.allocate(24 + d.length).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(cmd).putInt(a0).putInt(a1).putInt(d.length).putInt(sum).putInt(~cmd).put(d);
        out.write(b.array());
        out.flush();
    }

    @Override public void close() throws IOException { sock.close(); }

    /** Chave pública no formato próprio do Android (RSA 2048, little endian). */
    static byte[] publicKey(RSAPublicKey k) throws Exception {
        BigInteger n = k.getModulus(), w = BigInteger.ONE.shiftLeft(32);
        ByteBuffer b = ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN);
        b.putInt(64).putInt(w.subtract(n.modInverse(w)).intValue());
        le(b, n);
        le(b, BigInteger.ONE.shiftLeft(4096).mod(n));
        b.putInt(k.getPublicExponent().intValue());
        return (b64(b.array()) + " controle@tv\0").getBytes("UTF-8");
    }
    private static void le(ByteBuffer b, BigInteger v) {
        for (int i = 0; i < 64; i++) b.putInt(v.shiftRight(32 * i).intValue());
    }
    static String b64(byte[] d) {
        String t = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/";
        StringBuilder s = new StringBuilder();
        for (int i = 0; i < d.length; i += 3) {
            int v = (d[i] & 255) << 16 | (i + 1 < d.length ? (d[i + 1] & 255) << 8 : 0) | (i + 2 < d.length ? d[i + 2] & 255 : 0);
            s.append(t.charAt(v >> 18)).append(t.charAt(v >> 12 & 63))
             .append(i + 1 < d.length ? t.charAt(v >> 6 & 63) : '=').append(i + 2 < d.length ? t.charAt(v & 63) : '=');
        }
        return s.toString();
    }

    static KeyPair loadKey(File f) throws Exception {
        KeyFactory kf = KeyFactory.getInstance("RSA");
        if (f.length() > 0) {
            byte[] d = new byte[(int) f.length()];
            try (DataInputStream i = new DataInputStream(new FileInputStream(f))) { i.readFully(d); }
            RSAPrivateCrtKey p = (RSAPrivateCrtKey) kf.generatePrivate(new PKCS8EncodedKeySpec(d));
            return new KeyPair(kf.generatePublic(new java.security.spec.RSAPublicKeySpec(p.getModulus(), p.getPublicExponent())), p);
        }
        KeyPairGenerator g = KeyPairGenerator.getInstance("RSA");
        g.initialize(2048);
        KeyPair p = g.generateKeyPair();
        try (FileOutputStream o = new FileOutputStream(f)) { o.write(p.getPrivate().getEncoded()); }
        return p;
    }
}
