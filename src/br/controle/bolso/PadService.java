package br.controle.bolso;

import android.app.*;
import android.content.Intent;
import android.os.*;
import java.io.*;
import java.security.KeyPair;

/** Fica vivo com o jogo na frente: servidor da página + controle virtual. */
public class PadService extends Service {
    static final int PORT = 8080;
    static volatile String pad = "wait", detail = "";
    static volatile boolean phone, running;
    private Web web;
    private volatile Adb adb;
    private volatile boolean stop;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override public void onCreate() {
        running = true;
        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) {
            getSystemService(NotificationManager.class).createNotificationChannel(
                new NotificationChannel("pad", "Controle", NotificationManager.IMPORTANCE_LOW));
            b = new Notification.Builder(this, "pad");
        } else b = new Notification.Builder(this);
        startForeground(1, b.setSmallIcon(R.drawable.icon).setContentTitle("Controle de bolso ligado")
            .setContentIntent(PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class), PendingIntent.FLAG_IMMUTABLE)).build());
        new Thread(this::loop).start();
    }

    private void loop() {
        try {
            ByteArrayOutputStream p = new ByteArrayOutputStream();
            try (InputStream in = getAssets().open("index.html")) {
                byte[] b = new byte[8192];
                for (int n; (n = in.read(b)) > 0; ) p.write(b, 0, n);
            }
            web = new Web(PORT, p.toByteArray(), new Web.Sink() {
                public void state(byte[] m) {
                    Adb a = adb;
                    if (a != null) try { a.state(m); } catch (IOException e) { /* o laço reconecta */ }
                }
                public void phone(boolean on) { phone = on; }
            });
            KeyPair key = Adb.loadKey(new File(getFilesDir(), "adb.key"));
            while (!stop) {
                Adb a = adb = new Adb(key);
                try { a.run(5555, this::set); }
                catch (java.net.ConnectException | java.net.SocketTimeoutException e) { detail = "" + e.getMessage(); set("closed"); }
                catch (Exception e) { detail = "" + e.getMessage(); set("error"); }
                finally { a.close(); }
                if (!stop) Thread.sleep(3000);
            }
        } catch (Exception e) { detail = "" + e; set("error"); }
    }

    private void set(String s) {
        pad = s;
        android.util.Log.i("Controle", "estado=" + s + " " + detail);
        if (web != null) web.status(s);
    }

    @Override public void onDestroy() {
        stop = true;
        running = phone = false;
        pad = "wait";
        new Thread(() -> {
            try { if (web != null) web.close(); if (adb != null) adb.close(); } catch (IOException e) { /* saindo */ }
        }).start();
    }
}
