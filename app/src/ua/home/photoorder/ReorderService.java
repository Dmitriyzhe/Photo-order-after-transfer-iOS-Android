package ua.home.photoorder;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.database.Cursor;
import android.media.MediaScannerConnection;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.os.IBinder;
import android.os.PowerManager;
import android.os.StatFs;

import java.io.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Re-adds every file from reorder.list in list order (the list is sorted oldest -> newest by
 * shooting date), so the phone's "date added" follows the shooting date.
 *
 * Per file: copy next to it (hidden name) -> compare byte-for-byte -> delete original ->
 * rename copy to the original name -> ask the media scanner to re-read it -> wait 1 s.
 * The original is deleted only when an identical copy exists.
 *
 * Modes: "check" (changes nothing), "test" (last N entries = newest), "run" (all, resumable).
 */
public class ReorderService extends Service {
    static final String ROOT = Environment.getExternalStorageDirectory().getPath() + "/";
    public static final File DIR = new File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), "PhotoOrder");
    static final File LIST = new File(DIR, "reorder.list");
    static final File POS = new File(DIR, "reorder.pos");
    static final File LOG = new File(DIR, "reorder.log");
    static final String TMP_PREFIX = ".reorder_tmp_";
    static final int TEST_COUNT = 20;
    static final Set<String> EXT = new HashSet<String>(Arrays.asList(
            "jpg", "jpeg", "heic", "heif", "png", "webp", "gif", "dng",
            "mp4", "mov", "3gp", "m4v"));

    public static volatile boolean running = false;
    public static volatile boolean stopRequested = false;
    public static volatile String status = "Не запущено";

    private PowerManager.WakeLock wakeLock;
    private NotificationManager nm;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        if (running) return START_NOT_STICKY;
        final String mode = intent != null && intent.getStringExtra("mode") != null
                ? intent.getStringExtra("mode") : "check";
        nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel("work", "Робота", NotificationManager.IMPORTANCE_LOW));
        startForeground(1, note("Запуск…"), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "photoorder:work");
        wakeLock.acquire();
        running = true;
        stopRequested = false;
        new Thread(new Runnable() { public void run() {
            try { work(mode); }
            catch (Throwable t) { log("ERROR " + t); status = "Помилка: " + t.getMessage(); }
            finally {
                running = false;
                if (wakeLock.isHeld()) wakeLock.release();
                stopForeground(STOP_FOREGROUND_DETACH);
                nm.notify(1, note(status));
                stopSelf();
            }
        }}).start();
        return START_NOT_STICKY;
    }

    private Notification note(String text) {
        return new Notification.Builder(this, "work")
                .setSmallIcon(android.R.drawable.ic_popup_sync)
                .setContentTitle("Порядок фото")
                .setContentText(text)
                .setOngoing(running)
                .build();
    }

    private void setStatus(String s) {
        status = s;
        nm.notify(1, note(s));
    }

    // ---------------------------------------------------------------- main loop
    private void work(String mode) throws IOException {
        DIR.mkdirs();
        // A fresh list is built for "check", for "test", and for a "run" that starts from the beginning.
        // A resumed "run" keeps the existing list so the position stays valid.
        boolean resume = mode.equals("run") && readPos() > 0 && LIST.isFile();
        if (!resume) {
            setStatus("Складаю список…");
            int n = buildList();
            log("list built from media database: " + n + " files");
        }
        if (!LIST.isFile()) { setStatus("Немає списку " + LIST); log("no list"); return; }
        List<String> all = readLines(LIST);
        log("=== " + mode + ": list has " + all.size() + " entries");
        recover(all, !mode.equals("check"));

        List<String> todo = all;
        int start = 0;
        if (mode.equals("test")) todo = all.subList(Math.max(0, all.size() - TEST_COUNT), all.size());
        if (mode.equals("run")) start = readPos();

        int done = 0, refused = 0, missing = 0, failed = 0;
        for (int i = start; i < todo.size(); i++) {
            String p = todo.get(i);
            if (stopRequested) { log("stopped by user at " + i); setStatus("Зупинено на " + i + " з " + todo.size()); return; }
            if (!allowed(p)) { refused++; log("REFUSED " + p); continue; }
            File f = new File(p);
            if (!f.isFile()) { missing++; log("MISSING " + p); if (mode.equals("run")) writePos(i + 1); continue; }
            if (mode.equals("check")) { done++; continue; }

            long need = f.length() + 1024L * 1024 * 1024;
            if (new StatFs(ROOT).getAvailableBytes() < need) { log("LOW SPACE at " + i); setStatus("Мало місця, зупинено на " + i); return; }

            if (readd(f)) done++; else failed++;
            if (mode.equals("run")) writePos(i + 1);
            if ((i + 1) % 20 == 0 || i + 1 == todo.size()) setStatus((i + 1) + " з " + todo.size() + " (помилок: " + failed + ")");
            if ((i + 1) % 100 == 0) log("progress " + (i + 1) + "/" + todo.size());
            try { Thread.sleep(1000); } catch (InterruptedException ignored) {}
        }
        if (mode.equals("run")) POS.delete();   // finished: a later run starts from the beginning
        String s = mode + " готово: оброблено " + done + ", пропущено " + refused + ", не знайдено " + missing + ", помилок " + failed;
        log(s);
        setStatus(s);
    }

    private boolean readd(File f) {
        File tmp = new File(f.getParentFile(), TMP_PREFIX + f.getName());
        long mtime = f.lastModified();
        try {
            copy(f, tmp);
            tmp.setLastModified(mtime);
            if (!same(f, tmp)) { tmp.delete(); log("COPY MISMATCH, original untouched: " + f); return false; }
        } catch (IOException e) {
            tmp.delete(); log("COPY FAIL, original untouched: " + f + " " + e); return false;
        }
        if (!f.delete()) { tmp.delete(); log("DELETE FAIL, original untouched: " + f); return false; }
        if (!tmp.renameTo(f)) {
            log("RENAME FAIL, copy kept as " + tmp + " — stopping");
            stopRequested = true;
            return false;
        }
        f.setLastModified(mtime);
        scan(f);
        return true;
    }

    /**
     * Builds reorder.list from the phone's media database: every photo and video, oldest first.
     * Files without a shooting date go first (ordered by file date), so they end up at the
     * bottom of "Recent" instead of on top.
     */
    private int buildList() throws IOException {
        Uri uri = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY);
        String[] proj = {"_data", "datetaken", "date_modified"};
        List<long[]> keys = new ArrayList<long[]>();
        List<String> paths = new ArrayList<String>();
        Cursor c = getContentResolver().query(uri, proj, "media_type IN (1,3)", null, null);
        if (c == null) return 0;
        try {
            while (c.moveToNext()) {
                String p = c.getString(0);
                if (p == null || !allowed(p)) continue;
                boolean dated = !c.isNull(1) && c.getLong(1) > 0;
                long t = dated ? c.getLong(1) : c.getLong(2) * 1000L;
                keys.add(new long[]{dated ? 1 : 0, t, paths.size()});
                paths.add(p);
            }
        } finally { c.close(); }
        final List<String> ps = paths;
        Collections.sort(keys, new Comparator<long[]>() {
            public int compare(long[] a, long[] b) {
                if (a[0] != b[0]) return a[0] < b[0] ? -1 : 1;
                if (a[1] != b[1]) return a[1] < b[1] ? -1 : 1;
                return ps.get((int) a[2]).compareTo(ps.get((int) b[2]));
            }
        });
        Writer w = new OutputStreamWriter(new FileOutputStream(LIST), "UTF-8");
        try { for (long[] k : keys) w.write(ps.get((int) k[2]) + "\n"); }
        finally { w.close(); }
        return keys.size();
    }

    /** A previous run may have died between "delete original" and "rename copy back". */
    private void recover(List<String> all, boolean apply) {
        Set<String> dirs = new HashSet<String>();
        for (String p : all) { int k = p.lastIndexOf('/'); if (k > 0) dirs.add(p.substring(0, k)); }
        for (String d : dirs) {
            File[] files = new File(d).listFiles();
            if (files == null) continue;
            for (File tmp : files) {
                if (!tmp.getName().startsWith(TMP_PREFIX)) continue;
                File orig = new File(d, tmp.getName().substring(TMP_PREFIX.length()));
                try {
                    if (orig.isFile()) {
                        if (same(orig, tmp)) { if (apply) tmp.delete(); log("RECOVER: leftover copy removed, original intact: " + orig); }
                        else log("RECOVER CONFLICT, both left untouched: " + orig);
                    } else {
                        if (apply) { tmp.renameTo(orig); scan(orig); }
                        log("RECOVER: original restored from copy: " + orig);
                    }
                } catch (IOException e) { log("RECOVER ERROR " + orig + " " + e); }
            }
        }
    }

    static boolean allowed(String p) {
        if (!p.startsWith(ROOT) || p.startsWith(ROOT + "Android/") || p.contains("/../")) return false;
        int k = p.lastIndexOf('.');
        return k > 0 && EXT.contains(p.substring(k + 1).toLowerCase(Locale.ROOT));
    }

    private void scan(File f) {
        final CountDownLatch latch = new CountDownLatch(1);
        MediaScannerConnection.scanFile(this, new String[]{f.getAbsolutePath()}, null,
                new MediaScannerConnection.OnScanCompletedListener() {
                    public void onScanCompleted(String path, android.net.Uri uri) { latch.countDown(); }
                });
        try { if (!latch.await(20, TimeUnit.SECONDS)) log("SCAN TIMEOUT " + f); } catch (InterruptedException ignored) {}
    }

    // ---------------------------------------------------------------- helpers
    static void copy(File a, File b) throws IOException {
        InputStream in = new FileInputStream(a);
        OutputStream out = new FileOutputStream(b);
        try {
            byte[] buf = new byte[1 << 20];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            out.flush();
            ((FileOutputStream) out).getFD().sync();
        } finally { in.close(); out.close(); }
    }

    static boolean same(File a, File b) throws IOException {
        if (a.length() != b.length()) return false;
        InputStream x = new BufferedInputStream(new FileInputStream(a), 1 << 20);
        InputStream y = new BufferedInputStream(new FileInputStream(b), 1 << 20);
        try {
            byte[] p = new byte[1 << 16], q = new byte[1 << 16];
            while (true) {
                int n = readFully(x, p), m = readFully(y, q);
                if (n != m) return false;
                if (n <= 0) return true;
                for (int i = 0; i < n; i++) if (p[i] != q[i]) return false;
            }
        } finally { x.close(); y.close(); }
    }

    static int readFully(InputStream in, byte[] b) throws IOException {
        int t = 0;
        while (t < b.length) { int n = in.read(b, t, b.length - t); if (n < 0) break; t += n; }
        return t;
    }

    static List<String> readLines(File f) throws IOException {
        List<String> r = new ArrayList<String>();
        BufferedReader br = new BufferedReader(new InputStreamReader(new FileInputStream(f), "UTF-8"));
        try { String s; while ((s = br.readLine()) != null) { s = s.trim(); if (s.length() > 0) r.add(s); } }
        finally { br.close(); }
        return r;
    }

    static int readPos() {
        try { return Integer.parseInt(readLines(POS).get(0)); } catch (Exception e) { return 0; }
    }

    static void writePos(int i) {
        try { FileOutputStream o = new FileOutputStream(POS); o.write(String.valueOf(i).getBytes()); o.close(); }
        catch (IOException ignored) {}
    }

    static synchronized void log(String s) {
        try {
            FileOutputStream o = new FileOutputStream(LOG, true);
            String t = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(new Date());
            o.write((t + " " + s + "\n").getBytes("UTF-8"));
            o.close();
        } catch (IOException ignored) {}
    }
}
