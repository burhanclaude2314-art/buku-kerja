package id.bukukerja.app;

import android.Manifest;
import android.app.Activity;
import android.app.PendingIntent;
import android.content.Intent;
import android.content.pm.PackageInstaller;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.print.PrintAttributes;
import android.print.PrintManager;
import android.provider.Settings;
import android.util.Log;
import android.webkit.JavascriptInterface;
import android.webkit.ValueCallback;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceResponse;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Toast;

import com.google.firebase.messaging.FirebaseMessaging;

import org.json.JSONObject;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Menampilkan index.html dari dalam APK (tanpa internet) dan mengurus update dari GitHub Releases.
 * Catatan ada di localStorage untuk alamat HALAMAN. Jangan ganti alamat ini: catatan lama tidak akan terbaca.
 */
public class MainActivity extends Activity {
    private static final String TAG = "BukuKerja";
    private static final String HOST = "appassets.androidplatform.net";   // domain khusus Google untuk aset lokal
    private static final String HALAMAN = "https://" + HOST + "/index.html";
    private static final String RILIS = "https://github.com/burhanclaude2314-art/buku-kerja/releases/";
    private static final int PILIH_FILE = 1, SIMPAN_FILE = 2, IZIN_PASANG = 3;

    static volatile MainActivity aktif;

    private final ExecutorService kerja = Executors.newSingleThreadExecutor();
    private WebView web;
    private ValueCallback<Uri[]> callbackFile;
    private String isiCadangan;
    private byte[] isiBerkas;   // lampiran pesan yang sedang disimpan; menggantikan isiCadangan bila ada
    private volatile JSONObject rilisBaru;
    private volatile boolean sedangUpdate;
    private volatile boolean tugasDiminta;   // Work Task diketuk di widget
    private volatile boolean masukDiminta;   // amplop pesan diketuk di widget
    private volatile boolean referensiDiminta;   // ikon referensi diketuk di widget
    private volatile String pesanDibuka;   // id pesan dari notifikasi yang diketuk saat aplikasi baru dibuka

    @Override
    protected void onCreate(Bundle simpanan) {
        super.onCreate(simpanan);
        aktif = this;
        PesanMasuk.siapkanSaluran(this);
        if (simpanan == null) {
            pesanDibuka = getIntent().getStringExtra("pesan");
            tugasDiminta = getIntent().getBooleanExtra("tugas", false);
            masukDiminta = getIntent().getBooleanExtra("masuk", false);
            referensiDiminta = getIntent().getBooleanExtra("referensi", false);
        }
        web = new WebView(this);
        int latar = getSharedPreferences("tampilan", MODE_PRIVATE).getInt("latar", getColor(R.color.meja));
        web.setBackgroundColor(latar);
        aturBilah(latar);
        setContentView(web);

        WebSettings s = web.getSettings();
        s.setJavaScriptEnabled(true);
        s.setDomStorageEnabled(true);
        s.setAllowFileAccess(false);
        s.setAllowContentAccess(false);
        s.setTextZoom(100);   // ukuran huruf sistem tidak boleh menggeser tulisan dari garis kertas
        web.addJavascriptInterface(new Jembatan(), "Android");

        web.setWebViewClient(new WebViewClient() {
            @Override
            public WebResourceResponse shouldInterceptRequest(WebView v, WebResourceRequest req) {
                if (!HOST.equals(req.getUrl().getHost())) return null;
                try {
                    if ("/index.html".equals(req.getUrl().getPath()))
                        return new WebResourceResponse("text/html", "utf-8", getAssets().open("index.html"));
                } catch (IOException e) {
                    Log.e(TAG, "index.html tidak terbaca", e);
                }
                return new WebResourceResponse("text/plain", "utf-8", 404, "Not Found", null,
                        new ByteArrayInputStream(new byte[0]));
            }

            @Override
            public boolean shouldOverrideUrlLoading(WebView v, WebResourceRequest req) {
                return !HALAMAN.equals(req.getUrl().toString());   // jembatan hanya untuk halaman sendiri
            }
        });
        web.setWebChromeClient(new WebChromeClient() {
            @Override
            public boolean onShowFileChooser(WebView v, ValueCallback<Uri[]> cb, FileChooserParams p) {
                if (callbackFile != null) callbackFile.onReceiveValue(null);
                callbackFile = cb;
                Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*");
                return bukaAtauBatal(i, PILIH_FILE);
            }
        });
        web.loadUrl(HALAMAN);
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent.getBooleanExtra("tugas", false)) {
            tugasDiminta = true;   // diambil halaman sekarang, atau nanti bila halamannya masih dimuat
            web.evaluateJavascript("window.bukaTugasWidget && bukaTugasWidget()", null);
        }
        if (intent.getBooleanExtra("masuk", false)) {
            masukDiminta = true;   // diambil halaman sekarang, atau nanti bila halamannya masih dimuat
            web.evaluateJavascript("window.bukaMasukWidget && bukaMasukWidget()", null);
        }
        if (intent.getBooleanExtra("referensi", false)) {
            referensiDiminta = true;   // diambil halaman sekarang, atau nanti bila halamannya masih dimuat
            web.evaluateJavascript("window.bukaReferensiWidget && bukaReferensiWidget()", null);
        }
        String id = intent.getStringExtra("pesan");
        if (id == null) return;
        pesanDibuka = id;   // diambil halaman sekarang, atau nanti bila halamannya masih dimuat
        adaPesan();
    }

    /** Widget dicentang atau ditambah saat aplikasi masih hidup. */
    void adaUbahanTugas() {
        runOnUiThread(() -> {
            if (!isDestroyed()) web.evaluateJavascript("window.terimaUbahanTugas && terimaUbahanTugas()", null);
        });
    }

    /** Memberi tahu halaman ada pesan baru, sekaligus membuka pesan yang notifikasinya diketuk. */
    void adaPesan() {
        runOnUiThread(() -> {
            if (!isDestroyed()) web.evaluateJavascript(
                    "window.pesanBaru && void pesanBaru(Android.pesanDibuka())", null);
        });
    }

    private boolean bukaAtauBatal(Intent i, int kode) {
        try {
            startActivityForResult(i, kode);
            return true;
        } catch (RuntimeException e) {
            Log.e(TAG, "Tidak bisa membuka layar sistem", e);
            if (kode == PILIH_FILE) callbackFile = null;
            pesan("HP ini tidak punya aplikasi untuk membuka layar itu.");
            return false;
        }
    }

    @Override
    protected void onActivityResult(int kode, int hasil, Intent data) {
        super.onActivityResult(kode, hasil, data);
        Uri uri = hasil == RESULT_OK && data != null ? data.getData() : null;
        if (kode == PILIH_FILE && callbackFile != null) {
            callbackFile.onReceiveValue(uri == null ? null : new Uri[]{uri});
            callbackFile = null;
        } else if (kode == SIMPAN_FILE && uri != null) {
            tulisCadangan(uri);
        } else if (kode == IZIN_PASANG) {
            if (getPackageManager().canRequestPackageInstalls()) mulaiUpdate();
            else kirim("gagal", "pesan", "Izin memasang aplikasi belum diberikan.");
        }
    }

    private void tulisCadangan(Uri uri) {
        String isi = isiCadangan;
        byte[] berkas = isiBerkas;
        isiCadangan = null;
        isiBerkas = null;
        kerja.execute(() -> {
            boolean jadi = false;
            byte[] tulis = berkas != null ? berkas : isi != null ? isi.getBytes(StandardCharsets.UTF_8) : null;
            if (tulis != null) {
                try (OutputStream o = getContentResolver().openOutputStream(uri, "wt")) {
                    if (o != null) {
                        o.write(tulis);
                        jadi = true;
                    }
                } catch (Exception e) {
                    Log.e(TAG, "File gagal ditulis", e);
                }
            }
            if (berkas != null) pesan(jadi ? "Lampiran tersimpan." : "Lampiran gagal disimpan. Coba lagi.");
            else pesan(jadi ? "Cadangan tersimpan." : "Cadangan gagal disimpan. Coba lagi.");
        });
    }

    private void pesan(String teks) {
        runOnUiThread(() -> Toast.makeText(this, teks, Toast.LENGTH_LONG).show());
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("window.tombolKembali ? tombolKembali() : false", r -> {
            if (!"true".equals(r)) moveTaskToBack(true);
        });
    }

    @Override
    protected void onPause() {
        web.evaluateJavascript("window.simpanSekarang && simpanSekarang()", null);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        if (aktif == this) aktif = null;
        kerja.shutdown();
        web.destroy();
        super.onDestroy();
    }

    /* ---------- Update ---------- */

    /** Memberi tahu halaman: infoUpdate({tahap, kunci: nilai, ...}). */
    void kirim(String tahap, Object... isi) {
        try {
            JSONObject o = new JSONObject().put("tahap", tahap);
            for (int i = 0; i < isi.length; i += 2) o.put((String) isi[i], isi[i + 1]);
            runOnUiThread(() -> {
                if (!isDestroyed()) web.evaluateJavascript("window.infoUpdate && infoUpdate(" + o + ")", null);
            });
        } catch (org.json.JSONException e) {
            Log.e(TAG, "kirim", e);
        }
    }

    private static HttpURLConnection sambung(String alamat) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(alamat).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(30000);
        c.setUseCaches(false);
        if (c.getResponseCode() != 200) {
            int kode = c.getResponseCode();
            c.disconnect();
            throw new IOException("HTTP " + kode);
        }
        return c;
    }

    private int kodeTerpasang() throws Exception {
        return getPackageManager().getPackageInfo(getPackageName(), 0).versionCode;
    }

    private void periksa(boolean manual) {
        try {
            HttpURLConnection c = sambung(RILIS + "latest/download/version.json");
            ByteArrayOutputStream b = new ByteArrayOutputStream();
            try (InputStream in = c.getInputStream()) {
                salin(in, b, null);
            } finally {
                c.disconnect();
            }
            JSONObject r = new JSONObject(b.toString("UTF-8"));
            if (!r.getString("versi").matches("\\d+(\\.\\d+)+") || !r.getString("sha256").matches("[0-9a-f]{64}"))
                throw new IOException("version.json tidak sah");
            if (r.getInt("kode") > kodeTerpasang()) {
                rilisBaru = r;
                kirim("ada", "versi", r.getString("versi"), "catatan", r.optString("catatan"),
                        "ukuran", r.getLong("ukuran"), "manual", manual);
            } else if (manual) kirim("terbaru");
        } catch (Exception e) {
            Log.w(TAG, "Cek update gagal", e);
            if (manual) kirim("gagal", "pesan", "Tidak bisa memeriksa update. Pastikan internet menyala.");
        }
    }

    private void mulaiUpdate() {
        JSONObject r = rilisBaru;
        if (r == null || sedangUpdate) return;
        if (!getPackageManager().canRequestPackageInstalls()) {
            kirim("izin");
            bukaAtauBatal(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                    Uri.parse("package:" + getPackageName())), IZIN_PASANG);
            return;
        }
        sedangUpdate = true;
        kerja.execute(() -> {
            try {
                File apk = new File(getCacheDir(), "update.apk");
                String sidik = r.getString("sha256");
                if (!apk.exists() || !sidik.equals(sha256(apk))) unduh(r, apk);
                if (!sidik.equals(sha256(apk))) {
                    apk.delete();
                    throw new IOException("Sidik jari APK tidak cocok");
                }
                kirim("pasang");
                pasang(apk);
            } catch (Exception e) {
                Log.e(TAG, "Update gagal", e);
                kirim("gagal", "pesan", "Update gagal diunduh. Periksa internet lalu coba lagi.");
            } finally {
                sedangUpdate = false;
            }
        });
    }

    private void unduh(JSONObject r, File tujuan) throws Exception {
        HttpURLConnection c = sambung(RILIS + "download/v" + r.getString("versi") + "/BukuKerja.apk");
        long total = Math.max(1, r.getLong("ukuran"));
        int[] terakhir = {-1};
        try (InputStream in = c.getInputStream(); OutputStream o = new FileOutputStream(tujuan)) {
            salin(in, o, n -> {
                int persen = (int) Math.min(100, n * 100 / total);
                if (persen != terakhir[0]) {
                    terakhir[0] = persen;
                    kirim("unduh", "persen", persen);
                }
            });
        } finally {
            c.disconnect();
        }
    }

    private void pasang(File apk) throws IOException {
        PackageInstaller pi = getPackageManager().getPackageInstaller();
        PackageInstaller.SessionParams p =
                new PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL);
        p.setAppPackageName(getPackageName());
        int id = pi.createSession(p);
        try (PackageInstaller.Session sesi = pi.openSession(id)) {
            try (InputStream in = new FileInputStream(apk);
                 OutputStream o = sesi.openWrite("BukuKerja.apk", 0, apk.length())) {
                salin(in, o, null);
                sesi.fsync(o);
            }
            int bendera = PendingIntent.FLAG_UPDATE_CURRENT
                    | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0);
            sesi.commit(PendingIntent.getBroadcast(this, id, new Intent(this, HasilPasang.class), bendera)
                    .getIntentSender());
        }
    }

    private interface Kemajuan { void sampai(long byteDisalin); }

    private static void salin(InputStream in, OutputStream o, Kemajuan k) throws IOException {
        byte[] b = new byte[65536];
        long total = 0;
        for (int n; (n = in.read(b)) > 0; ) {
            o.write(b, 0, n);
            total += n;
            if (k != null) k.sampai(total);
        }
    }

    private static String sha256(File f) throws Exception {
        MessageDigest d = MessageDigest.getInstance("SHA-256");
        try (InputStream in = new FileInputStream(f)) {
            byte[] b = new byte[65536];
            for (int n; (n = in.read(b)) > 0; ) d.update(b, 0, n);
        }
        return heks(d.digest());
    }

    private static String heks(byte[] b) {
        StringBuilder t = new StringBuilder();
        for (byte x : b) t.append(String.format("%02x", x));
        return t.toString();
    }

    /** Dipanggil dari index.html lewat window.Android. */
    /** Warna bilah status, bilah navigasi, dan latar mengikuti tema halaman (terang = hijau meja, gelap = hitam). */
    private void aturBilah(int warna) {
        getWindow().setStatusBarColor(warna);
        getWindow().setNavigationBarColor(warna);
        getWindow().getDecorView().setBackgroundColor(warna);
    }

    private class Jembatan {
        /** Dipanggil halaman setiap tema dipasang; diingat supaya aplikasi berikutnya langsung berwarna sama. */
        @JavascriptInterface
        public void warnaLatar(String hex) {
            int w;
            try {
                w = android.graphics.Color.parseColor(hex);
            } catch (IllegalArgumentException e) {
                return;
            }
            getSharedPreferences("tampilan", MODE_PRIVATE).edit().putInt("latar", w).apply();
            runOnUiThread(() -> {
                web.setBackgroundColor(w);
                aturBilah(w);
            });
        }

        @JavascriptInterface
        public String versi() {
            try {
                return getPackageManager().getPackageInfo(getPackageName(), 0).versionName;
            } catch (Exception e) {
                return "?";
            }
        }

        @JavascriptInterface
        public void cekUpdate(boolean manual) {
            if (!kerja.isShutdown()) kerja.execute(() -> periksa(manual));
        }

        @JavascriptInterface
        public void pasangUpdate() {
            runOnUiThread(MainActivity.this::mulaiUpdate);
        }

        /** Berlangganan (atau berhenti) pemberitahuan kotak pesan. Nama topiknya sidik jari kode, jadi tidak bisa ditebak. */
        @JavascriptInterface
        public void sambungPesan(String kode, boolean ya) {
            try {
                String topik = "kotak-" + heks(MessageDigest.getInstance("SHA-256")
                        .digest(kode.getBytes(StandardCharsets.UTF_8))).substring(0, 40);
                FirebaseMessaging fm = FirebaseMessaging.getInstance();
                if (ya) fm.setAutoInitEnabled(true);
                (ya ? fm.subscribeToTopic(topik) : fm.unsubscribeFromTopic(topik)).addOnCompleteListener(t -> {
                    if (!t.isSuccessful()) Log.w(TAG, "Langganan pesan gagal", t.getException());
                    else Log.i(TAG, "Langganan pesan " + (ya ? "aktif" : "berhenti"));
                });
            } catch (Exception e) {
                Log.e(TAG, "Pemberitahuan pesan tidak tersedia", e);   // pesan tetap bisa diambil saat aplikasi dibuka
            }
        }

        @JavascriptInterface
        public void izinNotifikasi() {
            if (Build.VERSION.SDK_INT < 33) return;
            runOnUiThread(() -> {
                if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                    requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 1);
            });
        }

        /** Apakah pop-up di atas aplikasi lain sudah diizinkan. */
        @JavascriptInterface
        public boolean popupAktif() {
            return Settings.canDrawOverlays(MainActivity.this);
        }

        @JavascriptInterface
        public void izinPopup() {
            runOnUiThread(() -> {
                try {
                    startActivity(new Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:" + getPackageName())));
                } catch (Exception e) {
                    Log.e(TAG, "Setelan pop-up tidak bisa dibuka", e);
                    Toast.makeText(MainActivity.this, "Buka Setelan HP, lalu izinkan Buku Kerja tampil di atas aplikasi lain.", Toast.LENGTH_LONG).show();
                }
            });
        }

        /** Menu ⋮ → Pintasan app: pilih aplikasi untuk baris ikon di widget. */
        @JavascriptInterface
        public void pintasanApp() {
            runOnUiThread(() -> startActivity(new Intent(MainActivity.this, PintasanApp.class)));
        }

        /** Salinan daftar Work Task untuk widget di layar utama. */
        @JavascriptInterface
        public void simpanTugas(String json) {
            try {
                WidgetTugas.simpan(getApplicationContext(), json);
            } catch (Exception e) {
                Log.e(TAG, "Widget tidak bisa diperbarui", e);   // daftar aslinya tetap aman di halaman
            }
        }

        /** Centang dan task baru dari widget yang belum masuk ke halaman. */
        @JavascriptInterface
        public String ubahanTugas() {
            return WidgetTugas.ubahan(getApplicationContext());
        }

        @JavascriptInterface
        public void ubahanTugasDiterima(int n) {
            WidgetTugas.diterima(getApplicationContext(), n);
        }

        /** Apakah aplikasi dibuka dari daftar di widget; hanya benar sekali. */
        @JavascriptInterface
        public boolean tugasDiminta() {
            boolean ya = tugasDiminta;
            tugasDiminta = false;
            return ya;
        }

        /** Apakah aplikasi dibuka dari amplop pesan di widget; hanya benar sekali. */
        @JavascriptInterface
        public boolean masukDiminta() {
            boolean ya = masukDiminta;
            masukDiminta = false;
            return ya;
        }

        /** Apakah aplikasi dibuka dari ikon referensi di widget; hanya benar sekali. */
        @JavascriptInterface
        public boolean referensiDiminta() {
            boolean ya = referensiDiminta;
            referensiDiminta = false;
            return ya;
        }

        /** Salinan Referensi atau Catatan bebas (jenis) buku yang sedang dibuka, untuk pop-up di widget. */
        @JavascriptInterface
        public void simpanTempel(String jenis, String buku, String judul, String isi) {
            WidgetTugas.simpanTempel(getApplicationContext(), jenis, buku, judul, isi);
        }

        /** Ubahan dari pop-up widget: JSON {buku, isi}, atau "" bila tidak ada. */
        @JavascriptInterface
        public String ubahanTempel(String jenis) {
            return WidgetTugas.ubahanTempel(getApplicationContext(), jenis);
        }

        @JavascriptInterface
        public void tempelDiterima(String jenis) {
            WidgetTugas.tempelDiterima(getApplicationContext(), jenis);
        }

        /** Jumlah pesan belum dibaca, untuk lencana di widget. */
        @JavascriptInterface
        public void jumlahPesan(int n) {
            WidgetTugas.jumlahPesan(getApplicationContext(), n);
        }

        /** Id pesan dari notifikasi yang membuka aplikasi; hanya diberikan sekali. */
        @JavascriptInterface
        public String pesanDibuka() {
            String id = pesanDibuka;
            pesanDibuka = null;
            return id == null ? "" : id;
        }

        /**
         * Link di dalam catatan dan pesan. Hanya http/https. Bila ada aplikasi yang terverifikasi pemilik situsnya
         * (misalnya link tiktok.com dan aplikasi TikTok), link langsung dibuka di aplikasi itu; selain itu selalu ke
         * browser, bukan ke aplikasi lain yang sekadar mengaku bisa membukanya.
         */
        @JavascriptInterface
        public void bukaLink(String alamat) {
            Uri uri = Uri.parse(alamat);
            if (!"https".equals(uri.getScheme()) && !"http".equals(uri.getScheme())) return;
            runOnUiThread(() -> {
                if (Build.VERSION.SDK_INT >= 30) {
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, uri).addCategory(Intent.CATEGORY_BROWSABLE)
                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_REQUIRE_NON_BROWSER));
                        return;
                    } catch (android.content.ActivityNotFoundException e) {
                        // tidak ada aplikasi terverifikasi: ke browser
                    }
                }
                Intent browser = new Intent(Intent.ACTION_VIEW, uri);
                browser.setSelector(new Intent(Intent.ACTION_VIEW, Uri.fromParts("http", "", null))
                        .addCategory(Intent.CATEGORY_BROWSABLE));
                try {
                    startActivity(browser);
                } catch (RuntimeException e) {
                    Log.w(TAG, "Browser utama tidak ditemukan", e);
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, uri));
                    } catch (RuntimeException e2) {
                        Log.e(TAG, "Tidak bisa membuka link", e2);
                        pesan("HP ini tidak punya browser untuk membuka link.");
                    }
                }
            });
        }

        /** Layar cetak Android: bisa "Simpan sebagai PDF" atau langsung ke printer. Isinya #cetak di index.html. */
        @JavascriptInterface
        public void cetak(String nama) {
            runOnUiThread(() -> {
                try {
                    PrintManager pm = (PrintManager) getSystemService(PRINT_SERVICE);
                    pm.print(nama, web.createPrintDocumentAdapter(nama), new PrintAttributes.Builder()
                            .setMediaSize(PrintAttributes.MediaSize.ISO_A4).build());
                } catch (RuntimeException e) {
                    Log.e(TAG, "Tidak bisa mencetak", e);
                    pesan("HP ini tidak bisa mencetak PDF.");
                }
            });
        }

        @JavascriptInterface
        public void simpanFile(String isi, String nama) {
            runOnUiThread(() -> {
                isiCadangan = isi;
                isiBerkas = null;
                bukaAtauBatal(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("application/json").putExtra(Intent.EXTRA_TITLE, nama), SIMPAN_FILE);
            });
        }

        /** Lampiran pesan (base64) disimpan ke tempat pilihan pengguna. */
        @JavascriptInterface
        public void simpanBerkas(String base64, String nama, String jenis) {
            byte[] isi;
            try {
                isi = android.util.Base64.decode(base64, android.util.Base64.DEFAULT);
            } catch (IllegalArgumentException e) {
                pesan("Lampiran rusak.");
                return;
            }
            runOnUiThread(() -> {
                isiCadangan = null;
                isiBerkas = isi;
                bukaAtauBatal(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType(jenis == null || jenis.isEmpty() ? "application/octet-stream" : jenis)
                        .putExtra(Intent.EXTRA_TITLE, nama), SIMPAN_FILE);
            });
        }
    }
}
