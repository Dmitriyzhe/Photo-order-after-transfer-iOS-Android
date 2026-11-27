package ua.home.photoorder;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.os.Handler;
import android.os.PowerManager;
import android.provider.Settings;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.File;
import java.io.RandomAccessFile;

public class MainActivity extends Activity {
    private TextView statusView, logView;
    private final Handler h = new Handler();

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(40, 120, 40, 40);

        statusView = new TextView(this);
        statusView.setTextSize(18);
        l.addView(statusView);

        l.addView(button("1. Дозвіл «Доступ до всіх файлів»", new View.OnClickListener() { public void onClick(View v) {
            startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION, Uri.parse("package:" + getPackageName())));
        }}));
        l.addView(button("2. Без обмежень батареї", new View.OnClickListener() { public void onClick(View v) {
            startActivity(new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:" + getPackageName())));
        }}));
        l.addView(button("Перевірка (нічого не змінює)", start("check")));
        l.addView(button("Тест: 20 найновіших", start("test")));
        l.addView(button("Запустити все / продовжити", new View.OnClickListener() { public void onClick(View v) {
            new AlertDialog.Builder(MainActivity.this)
                    .setMessage("Запустити впорядкування всіх фото й відео? Телефон має бути на зарядці. Поки працює — нічого не знімати й не зберігати.")
                    .setPositiveButton("Запустити", new DialogInterface.OnClickListener() { public void onClick(DialogInterface d, int w) { launch("run"); }})
                    .setNegativeButton("Скасувати", null).show();
        }}));
        l.addView(button("Стоп", new View.OnClickListener() { public void onClick(View v) {
            ReorderService.stopRequested = true;
        }}));

        logView = new TextView(this);
        logView.setTextSize(12);
        logView.setTextIsSelectable(true);
        l.addView(logView);

        ScrollView sv = new ScrollView(this);
        sv.addView(l);
        setContentView(sv);
        if (checkSelfPermission("android.permission.POST_NOTIFICATIONS") != 0)
            requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"}, 1);
        refresh();
    }

    private Button button(String t, View.OnClickListener c) {
        Button b = new Button(this); b.setText(t); b.setAllCaps(false); b.setOnClickListener(c); return b;
    }

    private View.OnClickListener start(final String mode) {
        return new View.OnClickListener() { public void onClick(View v) { launch(mode); } };
    }

    private void launch(String mode) {
        if (!Environment.isExternalStorageManager()) { statusView.setText("Спершу дай дозвіл «Доступ до всіх файлів» (кнопка 1)"); return; }
        if (ReorderService.running) return;
        startForegroundService(new Intent(this, ReorderService.class).putExtra("mode", mode));
    }

    private void refresh() {
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        String perms = "Файли: " + (Environment.isExternalStorageManager() ? "✓" : "✗ немає дозволу")
                + "   Батарея: " + (pm.isIgnoringBatteryOptimizations(getPackageName()) ? "✓" : "✗ обмежена");
        statusView.setText(perms + "\n" + (ReorderService.running ? "ПРАЦЮЄ: " : "") + ReorderService.status);
        logView.setText(tail(new File(ReorderService.DIR, "reorder.log"), 4000));
        h.postDelayed(new Runnable() { public void run() { refresh(); } }, 2000);
    }

    @Override protected void onDestroy() { h.removeCallbacksAndMessages(null); super.onDestroy(); }

    static String tail(File f, int max) {
        try {
            RandomAccessFile r = new RandomAccessFile(f, "r");
            long len = r.length(), from = Math.max(0, len - max);
            byte[] b = new byte[(int) (len - from)];
            r.seek(from); r.readFully(b); r.close();
            return new String(b, "UTF-8");
        } catch (Exception e) { return ""; }
    }
}
