package com.pclink.app;

import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.view.Gravity;
import android.view.View;
import android.widget.*;
import android.net.wifi.WifiManager;
import java.net.*;
import java.io.*;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {
    TextView status;
    EditText pinInput;
    String pcIp = null;
    WifiManager.MulticastLock lock;

    public void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN);
        getWindow().setStatusBarColor(Color.rgb(17,19,24));
        getWindow().setNavigationBarColor(Color.rgb(17,19,24));
        WifiManager wm = (WifiManager)getApplicationContext().getSystemService(WIFI_SERVICE);
        lock = wm.createMulticastLock("pclink"); lock.setReferenceCounted(true); lock.acquire();

        LinearLayout layout = new LinearLayout(this);
        layout.setOrientation(LinearLayout.VERTICAL);
        layout.setGravity(Gravity.CENTER_HORIZONTAL);
        layout.setPadding(28, 38, 28, 24);
        layout.setBackgroundColor(Color.rgb(17,19,24));
        setContentView(layout);

        TextView title = new TextView(this); title.setText("PC LINK"); title.setTextColor(Color.WHITE); title.setTextSize(28); title.setGravity(Gravity.CENTER); title.setTypeface(null, 1);
        layout.addView(title, new LinearLayout.LayoutParams(-1, 70));

        status = new TextView(this); status.setText("Ищем компьютер в Wi-Fi..."); status.setTextColor(Color.LTGRAY); status.setTextSize(15); status.setGravity(Gravity.CENTER);
        layout.addView(status, new LinearLayout.LayoutParams(-1, 60));

        pinInput = new EditText(this); pinInput.setSingleLine(true); pinInput.setHint("Код с компьютера"); pinInput.setHintTextColor(0xff777777); pinInput.setTextColor(Color.WHITE); pinInput.setTextSize(18); pinInput.setGravity(Gravity.CENTER); pinInput.setInputType(2);
        pinInput.setBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff75d69c));
        layout.addView(pinInput, new LinearLayout.LayoutParams(-1, 58));

        Button refresh = new Button(this); refresh.setText("НАЙТИ КОМПЬЮТЕР"); layout.addView(refresh, new LinearLayout.LayoutParams(-1, 58));
        refresh.setOnClickListener(v -> discover());

        Button shutdown = new Button(this); shutdown.setText("ВЫКЛЮЧИТЬ ПК"); shutdown.setTextSize(18); shutdown.setAllCaps(false);
        LinearLayout.LayoutParams bp = new LinearLayout.LayoutParams(-1, 100); bp.topMargin = 26; layout.addView(shutdown, bp);
        shutdown.setOnClickListener(v -> sendShutdown());

        TextView foot = new TextView(this); foot.setText("Телефон и ПК должны быть в одной Wi-Fi сети"); foot.setTextColor(0xff858b98); foot.setTextSize(12); foot.setGravity(Gravity.CENTER); layout.addView(foot);
        discover();
    }

    void discover() {
        status.setText("Ищем компьютер...");
        new Thread(() -> {
            try {
                DatagramSocket s = new DatagramSocket(); s.setBroadcast(true); s.setSoTimeout(2500);
                byte[] data = "PCLINK_DISCOVER".getBytes(StandardCharsets.UTF_8);
                s.send(new DatagramPacket(data, data.length, InetAddress.getByName("255.255.255.255"), 37020));
                byte[] buf = new byte[512];
                DatagramPacket p = new DatagramPacket(buf, buf.length); s.receive(p);
                String response = new String(p.getData(), 0, p.getLength(), StandardCharsets.UTF_8);
                if (response.startsWith("PCLINK|")) {
                    pcIp = p.getAddress().getHostAddress();
                    runOnUiThread(() -> status.setText("Компьютер найден: " + pcIp));
                }
                s.close();
            } catch (Exception e) { runOnUiThread(() -> status.setText("ПК не найден. Проверьте одну Wi-Fi сеть и нажмите поиск.")); }
        }).start();
    }

    void sendShutdown() {
        final String pin = pinInput.getText().toString().trim();
        if (pcIp == null) { status.setText("Сначала найдите компьютер"); discover(); return; }
        if (pin.length() != 6) { status.setText("Введите 6-значный код с ПК"); return; }
        status.setText("Отправляем команду...");
        new Thread(() -> {
            try {
                URL url = new URL("http://" + pcIp + ":8765/shutdown");
                HttpURLConnection c = (HttpURLConnection)url.openConnection();
                c.setRequestMethod("POST"); c.setDoOutput(true); c.setConnectTimeout(3000); c.setReadTimeout(3000);
                c.setRequestProperty("Content-Type", "application/json");
                c.getOutputStream().write(("{\"pin\":\"" + pin + "\"}").getBytes(StandardCharsets.UTF_8));
                int code = c.getResponseCode();
                runOnUiThread(() -> status.setText(code == 200 ? "Команда отправлена. ПК выключится через 5 секунд." : "Ошибка: неверный код или нет доступа."));
                c.disconnect();
            } catch (Exception e) { runOnUiThread(() -> status.setText("Не удалось подключиться к ПК. Проверьте брандмауэр Windows.")); }
        }).start();
    }

    protected void onDestroy() { super.onDestroy(); if (lock != null && lock.isHeld()) lock.release(); }
}
