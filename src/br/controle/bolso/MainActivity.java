package br.controle.bolso;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Typeface;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.net.*;
import java.util.*;

public class MainActivity extends Activity {
    private final Handler ui = new Handler(Looper.getMainLooper());
    private TextView url, state, help;
    private Button power;

    @Override public void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout v = new LinearLayout(this);
        v.setOrientation(LinearLayout.VERTICAL);
        v.setGravity(Gravity.CENTER_VERTICAL);
        int p = px(56);
        v.setPadding(p, p / 2, p, p / 2);
        v.setBackgroundColor(0xFFF2553D);
        text(v, "Abra no Safari do iPhone, na mesma rede Wi-Fi", 22, 0xFFFFFFFF);
        url = text(v, "", 46, 0xFF26121A);
        url.setTypeface(Typeface.DEFAULT_BOLD);
        state = text(v, "", 26, 0xFFFFFFFF);
        state.setTypeface(Typeface.DEFAULT_BOLD);
        help = text(v, "", 18, 0xFFFFFFFF);
        power = new Button(this);
        power.setTextSize(18);
        power.setAllCaps(false);
        power.setOnClickListener(x -> {
            if (PadService.running) stopService(new Intent(this, PadService.class)); else start();
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-2, -2);
        lp.topMargin = px(24);
        v.addView(power, lp);
        setContentView(v);
        power.requestFocus();
        start();
    }

    /** O próprio controle não pode apertar "Desligar" sem querer nesta tela; só o controle remoto da TV. */
    @Override public boolean dispatchKeyEvent(KeyEvent e) {
        InputDevice d = e.getDevice();
        return d != null && "Controle de bolso".equals(d.getName()) || super.dispatchKeyEvent(e);
    }
    @Override public boolean dispatchGenericMotionEvent(MotionEvent e) {
        InputDevice d = e.getDevice();
        return d != null && "Controle de bolso".equals(d.getName()) || super.dispatchGenericMotionEvent(e);
    }

    private void start() {
        Intent i = new Intent(this, PadService.class);
        if (Build.VERSION.SDK_INT >= 26) startForegroundService(i); else startService(i);
    }

    private int px(int d) { return (int) (d * getResources().getDisplayMetrics().density); }

    private TextView text(LinearLayout v, String s, int sp, int color) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(sp);
        t.setTextColor(color);
        t.setPadding(0, px(6), 0, px(6));
        v.addView(t);
        return t;
    }

    private final Runnable tick = new Runnable() {
        public void run() {
            String ip = ip(), s, h = "";
            url.setText(ip == null ? "TV sem rede" : "http://" + ip + ":" + PadService.PORT);
            if (!PadService.running) s = "Controle desligado";
            else switch (PadService.pad) {
                case "ok":
                    s = PadService.phone ? "iPhone conectado, pode jogar" : "Pronto, esperando o iPhone";
                    h = "Pode sair desta tela e abrir o jogo. O controle continua ligado.";
                    break;
                case "perm":
                    s = "Aceite o pedido de depuração na tela";
                    h = "Marque \"Sempre permitir\" para não perguntar de novo.";
                    break;
                case "closed":
                    s = "A TV não abriu a depuração pela rede";
                    h = "Ligue a Depuração USB nas Opções do desenvolvedor e reinicie a TV. Se continuar assim, esta TV precisa de um computador para ativar.";
                    break;
                case "error":
                    s = "O controle virtual parou, tentando de novo";
                    h = PadService.detail;
                    break;
                default: s = "Ligando o controle";
            }
            state.setText(s);
            help.setText(h);
            power.setText(PadService.running ? "Desligar controle" : "Ligar controle");
            ui.postDelayed(this, 500);
        }
    };

    @Override protected void onResume() { super.onResume(); ui.post(tick); }
    @Override protected void onPause() { super.onPause(); ui.removeCallbacks(tick); }

    private static String ip() {
        try {
            for (NetworkInterface n : Collections.list(NetworkInterface.getNetworkInterfaces()))
                if (n.isUp() && !n.isLoopback() && n.getName().matches("(wlan|eth).*"))
                    for (InetAddress a : Collections.list(n.getInetAddresses()))
                        if (a instanceof Inet4Address) return a.getHostAddress();
        } catch (Exception e) { /* sem rede */ }
        return null;
    }
}
