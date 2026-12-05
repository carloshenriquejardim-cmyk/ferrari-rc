package com.meucarrinho.ferrarirc;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.*;
import android.bluetooth.le.*;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
    static final UUID SVC = UUID.fromString("0000fff0-0000-1000-8000-00805f9b34fb");
    static final UUID CHR = UUID.fromString("0000fff1-0000-1000-8000-00805f9b34fb");
    static final int RED = Color.rgb(212, 0, 0), DARK = Color.rgb(42, 10, 12), YEL = Color.rgb(255, 210, 0);

    boolean fwd, back, left, right, light, turbo, donut, mode2;
    BluetoothAdapter adapter; BluetoothLeScanner scanner; BluetoothGatt gatt; BluetoothGattCharacteristic ch;
    volatile boolean busy; long lastWrite;
    final Handler h = new Handler(Looper.getMainLooper());
    TextView status, hex; boolean scanning;

    byte[] packet() {
        return new byte[]{(byte) (mode2 ? 2 : 1), b(fwd), b(!fwd && back), b(left), b(!left && right), b(light), b(turbo), b(donut)};
    }
    static byte b(boolean v) { return (byte) (v ? 1 : 0); }

    final Runnable loop = new Runnable() { public void run() {
        byte[] p = packet();
        StringBuilder sb = new StringBuilder();
        for (byte x : p) sb.append(String.format("%02x ", x));
        hex.setText(sb.toString().trim());
        if (gatt != null && ch != null && (!busy || System.currentTimeMillis() - lastWrite > 300)) {
            try {
                ch.setWriteType(BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE);
                ch.setValue(p);
                busy = gatt.writeCharacteristic(ch);
                lastWrite = System.currentTimeMillis();
            } catch (SecurityException e) { setStatus("Sem permissão de Bluetooth"); }
        }
        h.postDelayed(this, 50);
    }};

    @Override protected void onCreate(Bundle s) {
        super.onCreate(s);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        buildUi();
        adapter = BluetoothAdapter.getDefaultAdapter();
        h.post(loop);
        if (adapter == null) { setStatus("Este celular não tem Bluetooth"); return; }
        askPermsThenScan();
    }

    void askPermsThenScan() {
        List<String> need = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 31) { need.add(Manifest.permission.BLUETOOTH_SCAN); need.add(Manifest.permission.BLUETOOTH_CONNECT); }
        else if (Build.VERSION.SDK_INT >= 23) need.add(Manifest.permission.ACCESS_FINE_LOCATION);
        List<String> missing = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 23) for (String p : need) if (checkSelfPermission(p) != PackageManager.PERMISSION_GRANTED) missing.add(p);
        if (!missing.isEmpty()) { requestPermissions(missing.toArray(new String[0]), 1); return; }
        startScan();
    }
    @Override public void onRequestPermissionsResult(int c, String[] p, int[] r) { startScan(); }
    @Override protected void onActivityResult(int req, int res, Intent d) { startScan(); }

    void startScan() {
        try {
            if (!adapter.isEnabled()) {
                setStatus("Ligue o Bluetooth");
                startActivityForResult(new Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE), 2);
                return;
            }
            scanner = adapter.getBluetoothLeScanner();
            if (scanner == null || scanning) return;
            scanning = true;
            setStatus("Procurando carrinho… (ligue o carrinho)");
            scanner.startScan(null, new ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build(), scanCb);
        } catch (SecurityException e) { setStatus("Permita o Bluetooth/Localização nas configurações"); }
    }

    final ScanCallback scanCb = new ScanCallback() {
        @Override public void onScanResult(int type, ScanResult r) {
            try {
                String name = r.getDevice().getName();
                if (name == null && r.getScanRecord() != null) name = r.getScanRecord().getDeviceName();
                boolean hasSvc = r.getScanRecord() != null && r.getScanRecord().getServiceUuids() != null
                        && r.getScanRecord().getServiceUuids().contains(new ParcelUuid(SVC));
                if (gatt != null || !(hasSvc || (name != null && (name.startsWith("SL") || name.startsWith("Shell"))))) return;
                scanner.stopScan(this); scanning = false;
                setStatus("Conectando a " + name + "…");
                final String n = name;
                gatt = Build.VERSION.SDK_INT >= 23
                        ? r.getDevice().connectGatt(MainActivity.this, false, gattCb(n), BluetoothDevice.TRANSPORT_LE)
                        : r.getDevice().connectGatt(MainActivity.this, false, gattCb(n));
            } catch (SecurityException e) { setStatus("Sem permissão de Bluetooth"); }
        }
        @Override public void onScanFailed(int code) { scanning = false; setStatus("Falha na busca (" + code + ")"); }
    };

    BluetoothGattCallback gattCb(final String name) { return new BluetoothGattCallback() {
        @Override public void onConnectionStateChange(BluetoothGatt g, int st, int ns) {
            try {
                if (ns == BluetoothProfile.STATE_CONNECTED) { setStatus("Conectado, preparando…"); g.discoverServices(); }
                else if (ns == BluetoothProfile.STATE_DISCONNECTED) {
                    g.close(); gatt = null; ch = null; busy = false;
                    h.post(new Runnable() { public void run() { setStatus("Desconectado – procurando…"); startScan(); } });
                }
            } catch (SecurityException e) { setStatus("Sem permissão de Bluetooth"); }
        }
        @Override public void onServicesDiscovered(BluetoothGatt g, int st) {
            BluetoothGattService s = g.getService(SVC);
            if (s != null) ch = s.getCharacteristic(CHR);
            setStatus(ch != null ? "✅ " + name : "Conectado, mas controle não encontrado");
        }
        @Override public void onCharacteristicWrite(BluetoothGatt g, BluetoothGattCharacteristic c, int st) { busy = false; }
    }; }

    void setStatus(final String t) { h.post(new Runnable() { public void run() { status.setText(t); } }); }

    // ---------- UI ----------
    int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    GradientDrawable bg(int color, boolean round) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color); d.setStroke(dp(2), Color.argb(60, 255, 255, 255));
        if (round) d.setShape(GradientDrawable.OVAL); else d.setCornerRadius(dp(12));
        return d;
    }
    interface Setter { void set(boolean v); }

    Button hold(String label, final Setter s) {
        final Button bt = new Button(this);
        bt.setText(label); bt.setTextSize(30); bt.setTextColor(Color.WHITE);
        bt.setBackground(bg(DARK, true));
        bt.setOnTouchListener(new View.OnTouchListener() { public boolean onTouch(View v, MotionEvent e) {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) { s.set(true); bt.setBackground(bg(RED, true)); }
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) { s.set(false); bt.setBackground(bg(DARK, true)); }
            return true;
        }});
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(dp(96), dp(96));
        lp.setMargins(dp(8), dp(8), dp(8), dp(8)); bt.setLayoutParams(lp);
        return bt;
    }
    Button toggle(String label, final Setter s) {
        final Button bt = new Button(this);
        final boolean[] on = {false};
        bt.setText(label); bt.setTextColor(Color.WHITE); bt.setAllCaps(false); bt.setBackground(bg(DARK, false));
        bt.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            on[0] = !on[0]; s.set(on[0]);
            bt.setBackground(bg(on[0] ? YEL : DARK, false)); bt.setTextColor(on[0] ? Color.BLACK : Color.WHITE);
        }});
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, dp(52), 1);
        lp.setMargins(dp(5), 0, dp(5), 0); bt.setLayoutParams(lp);
        return bt;
    }

    void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(Color.rgb(20, 4, 5));

        LinearLayout top = new LinearLayout(this);
        top.setBackgroundColor(Color.rgb(165, 13, 18)); top.setPadding(dp(16), dp(8), dp(16), dp(8));
        TextView title = new TextView(this); title.setText("🏎️ SF-25"); title.setTextColor(Color.WHITE); title.setTextSize(20);
        status = new TextView(this); status.setTextColor(Color.WHITE); status.setGravity(Gravity.END);
        status.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { if (gatt == null) startScan(); } });
        top.addView(title, new LinearLayout.LayoutParams(0, -2, 1)); top.addView(status, new LinearLayout.LayoutParams(0, -2, 2));
        root.addView(top);

        LinearLayout pad = new LinearLayout(this);
        pad.setGravity(Gravity.CENTER_VERTICAL); pad.setPadding(dp(12), 0, dp(12), 0);
        LinearLayout lr = new LinearLayout(this);
        lr.addView(hold("◀", new Setter() { public void set(boolean v) { left = v; } }));
        lr.addView(hold("▶", new Setter() { public void set(boolean v) { right = v; } }));
        LinearLayout ud = new LinearLayout(this); ud.setOrientation(LinearLayout.VERTICAL);
        ud.addView(hold("▲", new Setter() { public void set(boolean v) { fwd = v; } }));
        ud.addView(hold("▼", new Setter() { public void set(boolean v) { back = v; } }));
        pad.addView(lr); pad.addView(new View(this), new LinearLayout.LayoutParams(0, 1, 1)); pad.addView(ud);
        root.addView(pad, new LinearLayout.LayoutParams(-1, 0, 1));

        hex = new TextView(this); hex.setTextColor(Color.GRAY); hex.setGravity(Gravity.CENTER);
        hex.setTypeface(android.graphics.Typeface.MONOSPACE);
        root.addView(hex);

        LinearLayout bar = new LinearLayout(this); bar.setPadding(dp(10), dp(6), dp(10), dp(12));
        bar.addView(toggle("💡 Luz", new Setter() { public void set(boolean v) { light = v; } }));
        bar.addView(toggle("🔥 Turbo", new Setter() { public void set(boolean v) { turbo = v; } }));
        Button giro = toggle("🌀 Giro", null);
        giro.setOnClickListener(null);
        giro.setOnTouchListener(new View.OnTouchListener() { public boolean onTouch(View v, MotionEvent e) {
            int a = e.getActionMasked();
            if (a == MotionEvent.ACTION_DOWN) { donut = true; v.setBackground(bg(RED, false)); }
            else if (a == MotionEvent.ACTION_UP || a == MotionEvent.ACTION_CANCEL) { donut = false; v.setBackground(bg(DARK, false)); }
            return true;
        }});
        bar.addView(giro);
        bar.addView(toggle("Modo 2", new Setter() { public void set(boolean v) { mode2 = v; } }));
        root.addView(bar);
        setContentView(root);
    }

    @Override protected void onDestroy() {
        super.onDestroy(); h.removeCallbacksAndMessages(null);
        try { if (scanning) scanner.stopScan(scanCb); if (gatt != null) gatt.close(); } catch (SecurityException ignored) {}
    }
}
