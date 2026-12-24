package id.bukukerja.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.SystemClock;
import android.util.Log;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Widget Work Task di layar utama. Daftar aslinya ada di localStorage halaman; setiap berubah, halaman mengirim salinannya
 * ke sini lewat Android.simpanTugas.
 * Centang dan task baru dari widget langsung tampil di salinan, dan dicatat di antrean UBAHAN sampai halaman menerimanya:
 * {id, selesai} = centang, {id, teks} = task baru, {id, teks, ubah: true} = teks task diubah.
 */
public class WidgetTugas extends AppWidgetProvider {
    private static final String SIMPANAN = "widget", KUNCI = "tugas", UBAHAN = "ubahan", APLIKASI = "aplikasi", PESAN = "pesan_baru", TRANSPARAN = "transparan",
            REF_BUKU = "ref_buku", REF_JUDUL = "ref_judul",
            KETUK_ID = "ketuk_id", CATATAN = "catatan_widget", CATATAN_LAIN = "catatan_lain", KETUK_JAM = "ketuk_jam";
    private static final String CENTANG = "id.bukukerja.app.CENTANG";

    /** Salinan baru dari halaman: [{id, teks, selesai}]. */
    static synchronized void simpan(Context c, String json) throws JSONException {
        JSONArray d = new JSONArray(json), u = larik(c, UBAHAN);
        for (int i = 0; i < u.length(); i++) terapkan(d, u.getJSONObject(i));   // yang belum diterima halaman jangan hilang
        String isi = d.toString();
        if (isi.equals(baca(c))) return;
        simpanan(c).edit().putString(KUNCI, isi).commit();
        gambarUlang(c);
    }

    static void tambah(Context c, String teks) {
        String id = Long.toString(System.currentTimeMillis(), 36) + Long.toString((long) (Math.random() * 60466176), 36);
        try {
            ubah(c, new JSONObject().put("id", id).put("teks", teks));
        } catch (JSONException e) {
            Log.e("BukuKerja", "Task tidak tersimpan", e);
        }
    }

    /** Salinan daftar untuk pop-up Work Task: [{id, teks, selesai}]. */
    static synchronized JSONArray daftar(Context c) { return larik(c, KUNCI); }

    /** Sudah pernah dikirim halaman (aplikasi sudah dibuka sejak widget dipasang). */
    static boolean dimuat(Context c) { return baca(c) != null; }

    static void centang(Context c, String id, boolean selesai) {
        try {
            ubah(c, new JSONObject().put("id", id).put("selesai", selesai));
        } catch (JSONException e) {
            Log.e("BukuKerja", "Centang tidak tersimpan", e);
        }
    }

    /** Teks task diubah dari pop-up (ketuk 2x di daftar widget). */
    static void ubahTeks(Context c, String id, String teks) {
        try {
            ubah(c, new JSONObject().put("id", id).put("teks", teks).put("ubah", true));
        } catch (JSONException e) {
            Log.e("BukuKerja", "Task tidak tersimpan", e);
        }
    }

    /**
     * Satu isi baris pintasan widget: aplikasi (paket), atau grup seperti folder di layar utama HP (id, nama, isi paket).
     * Tersimpan di APLIKASI sebagai larik JSON: "nama.paket" atau {"id", "grup": nama, "isi": [paket, ...]}.
     */
    static final class Pintasan {
        static final int MAKS_GRUP = 9;   // isi paling banyak satu grup
        final String paket, id;
        String nama;
        final List<String> isi;

        Pintasan(String paket) { this.paket = paket; id = null; isi = null; }
        Pintasan(String id, String nama, List<String> isi) { paket = null; this.id = id; this.nama = nama; this.isi = isi; }
        static Pintasan grupBaru(String nama, List<String> isi) { return new Pintasan(Long.toString(System.currentTimeMillis(), 36), nama, isi); }
        boolean grup() { return isi != null; }
        boolean penuh() { return grup() && isi.size() >= MAKS_GRUP; }
    }

    /** Isi baris pintasan widget, urut sesuai dipasang. */
    static synchronized List<Pintasan> pintasan(Context c) {
        JSONArray a = larik(c, APLIKASI);
        List<Pintasan> hasil = new ArrayList<>();
        for (int i = 0; i < a.length(); i++) {
            Object o = a.opt(i);
            if (o instanceof String) hasil.add(new Pintasan((String) o));
            else if (o instanceof JSONObject) {
                JSONObject g = (JSONObject) o;
                JSONArray x = g.optJSONArray("isi");
                List<String> isi = new ArrayList<>();
                if (x != null) for (int k = 0; k < x.length(); k++) isi.add(x.optString(k));
                hasil.add(new Pintasan(g.optString("id", "g" + i), g.optString("grup", "Grup"), isi));
            }
        }
        return hasil;
    }

    static synchronized void simpanPintasan(Context c, List<Pintasan> d) {
        JSONArray a = new JSONArray();
        for (Pintasan p : d) {
            if (!p.grup()) { a.put(p.paket); continue; }
            try {
                a.put(new JSONObject().put("id", p.id).put("grup", p.nama).put("isi", new JSONArray(p.isi)));
            } catch (JSONException e) {
                Log.e("WidgetTugas", "Grup pintasan gagal disimpan", e);
            }
        }
        simpanan(c).edit().putString(APLIKASI, a.toString()).commit();
        gambarUlang(c);
    }

    /** Grup dengan id itu, hanya berisi aplikasi yang masih terpasang; null bila tidak ada. */
    static Pintasan grup(Context c, String id) {
        PackageManager pm = c.getPackageManager();
        for (Pintasan p : pintasan(c)) {
            if (!p.grup() || !p.id.equals(id)) continue;
            List<String> ada = new ArrayList<>();
            for (String q : p.isi) if (pm.getLaunchIntentForPackage(q) != null) ada.add(q);
            return new Pintasan(p.id, p.nama, ada);
        }
        return null;
    }

    static void ubahNamaGrup(Context c, String id, String nama) {
        List<Pintasan> d = pintasan(c);
        for (Pintasan p : d) if (p.grup() && p.id.equals(id)) p.nama = nama;
        simpanPintasan(c, d);
    }

    /** Ikon grup: kotak membulat transparan berisi ikon kecil (2x2, atau 3x3 bila lebih dari 4), seperti folder di layar utama HP. */
    static Bitmap gambarGrup(List<Drawable> ikon) {
        int n = ikon.size() > 4 ? 3 : 2, s = 144, tepi = n == 3 ? 18 : 22, sela = n == 3 ? 6 : 8, u = (s - 2 * tepi - (n - 1) * sela) / n;
        Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        Canvas k = new Canvas(b);
        Paint cat = new Paint(Paint.ANTI_ALIAS_FLAG);
        cat.setColor(0x47FFFFFF);
        k.drawRoundRect(new RectF(4, 4, s - 4, s - 4), 38, 38, cat);
        for (int i = 0; i < Math.min(n * n, ikon.size()); i++) {
            Drawable d = ikon.get(i);
            Drawable.ConstantState salin = d.getConstantState();
            if (salin != null) d = salin.newDrawable().mutate();   // jangan mengubah batas ikon yang sedang dipakai ImageView lain
            int x = tepi + (i % n) * (u + sela), y = tepi + (i / n) * (u + sela);
            d.setBounds(x, y, x + u, y + u);
            d.draw(k);
        }
        return b;
    }

    static List<Drawable> ikonAplikasi(PackageManager pm, List<String> paket) {
        List<Drawable> hasil = new ArrayList<>();
        for (String p : paket) {
            try {
                hasil.add(pm.getApplicationIcon(p));
            } catch (PackageManager.NameNotFoundException e) {
                // sudah dihapus dari HP
            }
        }
        return hasil;
    }

    /* Pop-up tulisan dari widget. jenis = "referensi" atau "bebas" (catatan bebas), sama dengan kunci di index.html.
       Kunci simpanan: <jenis>_isi (salinan) dan <jenis>_ubah (ada ubahan dari pop-up yang belum diambil halaman). */
    static boolean jenisSah(String jenis) {
        return "referensi".equals(jenis) || "bebas".equals(jenis);
    }

    /** Salinan tulisan buku yang sedang dibuka di aplikasi. Diabaikan selama ada ubahan dari pop-up yang belum diambil. */
    static synchronized void simpanTempel(Context c, String jenis, String buku, String judul, String isi) {
        if (!jenisSah(jenis)) return;
        SharedPreferences s = simpanan(c);
        SharedPreferences.Editor e = s.edit().putString(REF_BUKU, buku).putString(REF_JUDUL, judul);
        if (!s.getBoolean(jenis + "_ubah", false)) e.putString(jenis + "_isi", isi);
        e.apply();
    }

    static String tempelJudul(Context c) { return simpanan(c).getString(REF_JUDUL, ""); }

    static String tempelIsi(Context c, String jenis) {
        // salinan Referensi dari v1.0.30 tersimpan di kunci lama
        if ("referensi".equals(jenis) && !simpanan(c).contains("referensi_isi")) return simpanan(c).getString("ref_isi", "");
        return simpanan(c).getString(jenis + "_isi", "");
    }

    /** Ubahan dari pop-up: disimpan sebagai salinan baru dan ditandai untuk diambil halaman. */
    static synchronized void ubahTempel(Context c, String jenis, String isi) {
        if (!jenisSah(jenis)) return;
        simpanan(c).edit().putString(jenis + "_isi", isi).putBoolean(jenis + "_ubah", true).commit();
    }

    /** JSON {buku, isi} bila ada ubahan dari pop-up, atau "" bila tidak ada. */
    static synchronized String ubahanTempel(Context c, String jenis) {
        SharedPreferences s = simpanan(c);
        if (!jenisSah(jenis)) return "";
        boolean lama = "referensi".equals(jenis) && s.getBoolean("ref_ubah", false);   // antrean dari v1.0.30
        if (!s.getBoolean(jenis + "_ubah", false) && !lama) return "";
        try {
            return new org.json.JSONObject().put("buku", s.getString(REF_BUKU, "")).put("isi", tempelIsi(c, jenis)).toString();
        } catch (org.json.JSONException e) {
            return "";
        }
    }

    static synchronized void tempelDiterima(Context c, String jenis) {
        if (!jenisSah(jenis)) return;
        SharedPreferences.Editor e = simpanan(c).edit().putBoolean(jenis + "_ubah", false);
        if ("referensi".equals(jenis)) e.putBoolean("ref_ubah", false);
        e.apply();
    }

    /* Catatan widget: milik widget sendiri, tidak ikut buku mana pun dan tidak dikirim ke halaman.
       id "" = catatan bawaan (kunci CATATAN); yang lain ada di CATATAN_LAIN: [{id, judul, isi}]. */
    static JSONArray catatanLain(Context c) { return larik(c, CATATAN_LAIN); }

    private static JSONObject cariCatatan(JSONArray d, String id) {
        for (int i = 0; i < d.length(); i++) {
            JSONObject t = d.optJSONObject(i);
            if (t != null && id.equals(t.optString("id"))) return t;
        }
        return null;
    }

    /** Judul catatan, atau null bila id-nya bawaan atau sudah dihapus. */
    static String judulCatatan(Context c, String id) {
        JSONObject t = cariCatatan(catatanLain(c), id);
        return t == null ? null : t.optString("judul");
    }

    static String catatan(Context c, String id) {
        if (id.isEmpty()) return simpanan(c).getString(CATATAN, "");
        JSONObject t = cariCatatan(catatanLain(c), id);
        return t == null ? "" : t.optString("isi");
    }

    static synchronized void simpanCatatan(Context c, String id, String isi) {
        if (id.isEmpty()) simpanan(c).edit().putString(CATATAN, isi).commit();
        else ubahCatatan(c, id, "isi", isi);
    }

    static synchronized void namaiCatatan(Context c, String id, String judul) { ubahCatatan(c, id, "judul", judul); }

    private static void ubahCatatan(Context c, String id, String kunci, String nilai) {
        JSONArray d = catatanLain(c);
        JSONObject t = cariCatatan(d, id);
        if (t == null) return;
        try {
            t.put(kunci, nilai);
        } catch (JSONException e) {
            Log.e("BukuKerja", "Catatan tidak tersimpan", e);
            return;
        }
        simpanan(c).edit().putString(CATATAN_LAIN, d.toString()).commit();
    }

    /** Catatan baru yang masih kosong. Mengembalikan id-nya. */
    static synchronized String buatCatatan(Context c, String judul) {
        String id = Long.toString(System.currentTimeMillis(), 36);
        JSONArray d = catatanLain(c);
        while (cariCatatan(d, id) != null) id += "a";
        try {
            d.put(new JSONObject().put("id", id).put("judul", judul).put("isi", ""));
        } catch (JSONException e) {
            Log.e("BukuKerja", "Catatan tidak tersimpan", e);
            return "";
        }
        simpanan(c).edit().putString(CATATAN_LAIN, d.toString()).commit();
        return id;
    }

    static synchronized void hapusCatatan(Context c, String id) {
        JSONArray d = catatanLain(c), sisa = new JSONArray();
        for (int i = 0; i < d.length(); i++) {
            JSONObject t = d.optJSONObject(i);
            if (t != null && !id.equals(t.optString("id"))) sisa.put(t);
        }
        simpanan(c).edit().putString(CATATAN_LAIN, sisa.toString()).commit();
    }

    /** Transparansi latar widget dalam persen (0 = penuh, 90 = hampir tembus), dari Setelan widget. */
    static int transparan(Context c) {
        return simpanan(c).getInt(TRANSPARAN, 0);
    }

    static synchronized void simpanTransparan(Context c, int persen) {
        simpanan(c).edit().putInt(TRANSPARAN, persen).commit();
        gambarUlang(c);
    }

    /** Jumlah pesan belum dibaca dari halaman, untuk lencana amplop di widget. */
    static synchronized void jumlahPesan(Context c, int n) {
        if (simpanan(c).getInt(PESAN, 0) == n) return;
        simpanan(c).edit().putInt(PESAN, n).commit();
        gambarUlang(c);
    }

    /** Pesan baru datang saat aplikasi tertutup; angka pastinya dikirim halaman saat aplikasi dibuka. */
    static synchronized void tambahPesan(Context c) {
        jumlahPesan(c, simpanan(c).getInt(PESAN, 0) + 1);
    }

    /** Antrean perubahan dari widget, untuk halaman. */
    static synchronized String ubahan(Context c) {
        return larik(c, UBAHAN).toString();
    }

    /** Halaman sudah menyimpan n perubahan pertama. */
    static synchronized void diterima(Context c, int n) {
        JSONArray u = larik(c, UBAHAN), sisa = new JSONArray();
        for (int i = n; i < u.length(); i++) sisa.put(u.opt(i));
        simpanan(c).edit().putString(UBAHAN, sisa.toString()).commit();
    }

    private static synchronized void ubah(Context c, JSONObject x) throws JSONException {
        JSONArray d = larik(c, KUNCI);
        terapkan(d, x);
        simpanan(c).edit().putString(KUNCI, d.toString()).putString(UBAHAN, larik(c, UBAHAN).put(x).toString()).commit();
        gambarUlang(c);
        MainActivity layar = MainActivity.aktif;
        if (layar != null) layar.adaUbahanTugas();
    }

    private static void terapkan(JSONArray d, JSONObject x) throws JSONException {
        String id = x.getString("id");
        JSONObject t = null;
        for (int i = 0; i < d.length() && t == null; i++)
            if (id.equals(d.getJSONObject(i).optString("id"))) t = d.getJSONObject(i);
        if (x.has("teks")) {
            if (t == null) d.put(new JSONObject().put("id", id).put("teks", x.getString("teks")).put("selesai", false));
            else if (x.optBoolean("ubah")) t.put("teks", x.getString("teks"));
        } else if (t != null) t.put("selesai", x.getBoolean("selesai"));
    }

    private static void gambarUlang(Context c) {
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] id = m.getAppWidgetIds(new ComponentName(c, WidgetTugas.class));
        if (id.length > 0) perbarui(c, m, id);
    }

    private static String baca(Context c) {
        return simpanan(c).getString(KUNCI, null);
    }

    private static SharedPreferences simpanan(Context c) {
        return c.getSharedPreferences(SIMPANAN, Context.MODE_PRIVATE);
    }

    private static JSONArray larik(Context c, String kunci) {
        try {
            String s = simpanan(c).getString(kunci, null);
            return s == null ? new JSONArray() : new JSONArray(s);
        } catch (JSONException e) {
            Log.e("BukuKerja", "Daftar widget tidak terbaca", e);
            return new JSONArray();
        }
    }

    private static boolean selesai(JSONArray d, int i) {
        JSONObject t = d.optJSONObject(i);
        return t != null && t.optBoolean("selesai");
    }

    @Override
    public void onReceive(Context c, Intent i) {
        if (!CENTANG.equals(i.getAction())) {
            super.onReceive(c, i);
            return;
        }
        String id = i.getStringExtra("id");
        if (id == null) return;
        Context a = c.getApplicationContext();
        JSONObject t = cari(a, id);
        if (t == null) return;
        // Ketukan kedua di baris yang sama tak lama kemudian = ketuk 2x: centangnya dikembalikan dan pop-up ubah dibuka
        SharedPreferences s = simpanan(a);
        long kini = SystemClock.elapsedRealtime(), jam = s.getLong(KETUK_JAM, 0);
        boolean dua = id.equals(s.getString(KETUK_ID, null)) && kini >= jam && kini - jam < KETUK_DUA;
        s.edit().putString(KETUK_ID, dua ? null : id).putLong(KETUK_JAM, kini).commit();
        try {
            ubah(a, new JSONObject().put("id", id).put("selesai", !t.optBoolean("selesai")));
        } catch (JSONException e) {
            Log.e("BukuKerja", "Centang tidak tersimpan", e);
        }
        if (!dua) return;
        try {
            a.startActivity(new Intent(a, TambahTugas.class).putExtra("id", id).putExtra("teks", t.optString("teks"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        } catch (RuntimeException e) {
            Log.e("BukuKerja", "Pop-up ubah task tidak terbuka", e);
        }
    }

    private static final long KETUK_DUA = 500;   // ms antara dua ketukan yang dihitung sebagai ketuk 2x

    private static synchronized JSONObject cari(Context c, String id) {
        JSONArray d = larik(c, KUNCI);
        for (int i = 0; i < d.length(); i++) {
            JSONObject t = d.optJSONObject(i);
            if (t != null && id.equals(t.optString("id"))) return t;
        }
        return null;
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] id) {
        perbarui(c, m, id);
    }

    private static void perbarui(Context c, AppWidgetManager m, int[] id) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_tugas);
        v.setTextViewText(R.id.widget_kosong, baca(c) == null ? "Ketuk untuk memuat task" : "Belum ada task. Ketuk kolom di bawah.");
        v.setRemoteAdapter(R.id.widget_daftar, new Intent(c, Baris.class));
        v.setEmptyView(R.id.widget_daftar, R.id.widget_kosong);
        pasangPintasan(c, v);
        int pesan = simpanan(c).getInt(PESAN, 0);
        v.setTextViewText(R.id.widget_masuk_jumlah, pesan > 99 ? "99+" : String.valueOf(pesan));
        v.setViewVisibility(R.id.widget_masuk_jumlah, pesan > 0 ? android.view.View.VISIBLE : android.view.View.GONE);
        v.setContentDescription(R.id.widget_masuk, "Pesan masuk" + (pesan > 0 ? ", " + pesan + " belum dibaca" : ""));

        Intent buka = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Intent tugas = new Intent(buka).putExtra("tugas", true);
        int bendera = PendingIntent.FLAG_UPDATE_CURRENT;
        v.setOnClickPendingIntent(R.id.widget_logo, PendingIntent.getActivity(c, 10, buka, bendera | PendingIntent.FLAG_IMMUTABLE));
        v.setOnClickPendingIntent(R.id.widget_logo_atas, PendingIntent.getActivity(c, 10, buka, bendera | PendingIntent.FLAG_IMMUTABLE));
        // hanya bagian kertas yang membuka Work Task, sebagai pop-up di layar utama; latar gelap di bawah sengaja tidak bisa diketuk.
        // Sebelum aplikasi pernah dibuka belum ada daftarnya, jadi aplikasinya yang dibuka untuk memuat
        Intent popup = new Intent(c, DaftarTugas.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        v.setOnClickPendingIntent(R.id.widget_kertas_atas, PendingIntent.getActivity(c, 11, baca(c) == null ? tugas : popup,
                bendera | PendingIntent.FLAG_IMMUTABLE));
        int tebal = Math.round(255 * (100 - transparan(c)) / 100f);
        v.setInt(R.id.widget_latar_atas, "setImageAlpha", tebal);
        v.setInt(R.id.widget_latar_kepala, "setImageAlpha", tebal);
        v.setInt(R.id.widget_latar_bawah, "setImageAlpha", tebal);
        // Referensi muncul sebagai pop-up di atas layar utama, aplikasi tidak dibuka
        v.setOnClickPendingIntent(R.id.widget_referensi, PendingIntent.getActivity(c, 16, new Intent(c, PopupReferensi.class)
                .setData(android.net.Uri.fromParts("tempel", "referensi", null)).putExtra("jenis", "referensi")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK), bendera | PendingIntent.FLAG_IMMUTABLE));
        v.setOnClickPendingIntent(R.id.widget_bebas, PendingIntent.getActivity(c, 17, new Intent(c, PopupReferensi.class)
                .setData(android.net.Uri.fromParts("tempel", "catatan", null)).putExtra("jenis", "catatan")
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK), bendera | PendingIntent.FLAG_IMMUTABLE));
        v.setOnClickPendingIntent(R.id.widget_masuk, PendingIntent.getActivity(c, 15, new Intent(buka).putExtra("masuk", true),
                bendera | PendingIntent.FLAG_IMMUTABLE));
        v.setOnClickPendingIntent(R.id.widget_tambah, PendingIntent.getActivity(c, 13, new Intent(c, TambahTugas.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK), bendera | PendingIntent.FLAG_IMMUTABLE));
        // Baris diketuk = centang, ketuk 2x = ubah teks. Id task-nya diisi sistem ke template ini, jadi template harus bisa diubah
        v.setPendingIntentTemplate(R.id.widget_daftar, PendingIntent.getBroadcast(c, 12, new Intent(c, WidgetTugas.class).setAction(CENTANG),
                bendera | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0)));
        m.updateAppWidget(id, v);
        m.notifyAppWidgetViewDataChanged(id, R.id.widget_daftar);
    }

    /** Baris-baris task untuk ListView di widget. */
    public static class Baris extends RemoteViewsService {
        @Override
        public RemoteViewsFactory onGetViewFactory(Intent i) {
            Context c = getApplicationContext();
            return new RemoteViewsFactory() {
                private JSONArray d = new JSONArray();

                @Override public void onCreate() { }
                @Override public void onDataSetChanged() { d = larik(c, KUNCI); }
                @Override public void onDestroy() { }
                @Override public int getCount() { return d.length(); }
                @Override public RemoteViews getLoadingView() { return null; }
                @Override public int getViewTypeCount() { return 1; }
                @Override public long getItemId(int i) { return i; }
                @Override public boolean hasStableIds() { return false; }

                @Override
                public RemoteViews getViewAt(int i) {
                    RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_tugas_baris);
                    JSONObject t = d.optJSONObject(i);
                    boolean beres = selesai(d, i);
                    v.setTextViewText(R.id.widget_teks, t == null ? "" : t.optString("teks"));
                    v.setTextColor(R.id.widget_teks, beres ? 0xFF667085 : 0xFF1F2D47);
                    v.setInt(R.id.widget_teks, "setPaintFlags", Paint.ANTI_ALIAS_FLAG | (beres ? Paint.STRIKE_THRU_TEXT_FLAG : 0));
                    v.setImageViewResource(R.id.widget_centang, beres ? R.drawable.tugas_selesai : R.drawable.tugas_belum);
                    v.setContentDescription(R.id.widget_baris, (beres ? "Selesai: " : "Belum: ") + (t == null ? "" : t.optString("teks")));
                    v.setOnClickFillInIntent(R.id.widget_baris, new Intent()
                            .putExtra("id", t == null ? null : t.optString("id")).putExtra("selesai", !beres));
                    return v;
                }
            };
        }
    }

    private static final int KOLOM = 5;

    /**
     * Pintasan app sebagai baris-baris tetap berisi 5 ikon, ditutup tombol + Atur. Bukan daftar bergulir,
     * jadi bagian gelap selalu setinggi isinya dan hanya daftar task yang ikut berubah saat ukuran widget diubah.
     */
    private static void pasangPintasan(Context c, RemoteViews v) {
        PackageManager pm = c.getPackageManager();
        List<Pintasan> d = new ArrayList<>();
        for (Pintasan p : pintasan(c)) {   // yang sudah dihapus dari HP dilewati; grup yang tinggal 1 aplikasi tampil sebagai aplikasi itu
            if (!p.grup()) {
                if (pm.getLaunchIntentForPackage(p.paket) != null) d.add(p);
                continue;
            }
            Pintasan g = grup(c, p.id);
            if (g == null || g.isi.isEmpty()) continue;
            d.add(g.isi.size() == 1 ? new Pintasan(g.isi.get(0)) : g);
        }
        v.removeAllViews(R.id.widget_aplikasi);
        int jumlah = d.size() + 1;
        for (int awal = 0; awal < jumlah; awal += KOLOM) {
            RemoteViews baris = new RemoteViews(c.getPackageName(), R.layout.widget_ikon_baris);
            for (int k = awal; k < awal + KOLOM; k++) baris.addView(R.id.widget_ikon_baris, sel(c, pm, d, k));
            v.addView(R.id.widget_aplikasi, baris);
        }
    }

    private static RemoteViews sel(Context c, PackageManager pm, List<Pintasan> d, int k) {
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_ikon);
        int kunci = PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE;
        if (k > d.size()) {
            v.setViewVisibility(R.id.widget_ikon_akar, android.view.View.INVISIBLE);   // pengisi agar kolom tetap lurus
        } else if (k == d.size()) {
            v.setImageViewResource(R.id.widget_ikon, R.drawable.pintasan_tambah);
            v.setTextViewText(R.id.widget_ikon_nama, "Atur");
            v.setContentDescription(R.id.widget_ikon_akar, c.getString(R.string.pintasan_atur));
            v.setOnClickPendingIntent(R.id.widget_ikon_akar, PendingIntent.getActivity(c, 14, new Intent(c, PintasanApp.class)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK), kunci));
        } else if (d.get(k).grup()) {
            Pintasan g = d.get(k);
            v.setImageViewBitmap(R.id.widget_ikon, gambarGrup(ikonAplikasi(pm, g.isi)));
            v.setTextViewText(R.id.widget_ikon_nama, g.nama);
            v.setContentDescription(R.id.widget_ikon_akar, "Grup " + g.nama + ", " + g.isi.size() + " aplikasi");
            v.setOnClickPendingIntent(R.id.widget_ikon_akar, PendingIntent.getActivity(c, 40 + k, new Intent(c, PopupGrup.class)
                    .setData(android.net.Uri.fromParts("grup", g.id, null)).putExtra("grup", g.id)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK), kunci));
        } else {
            String p = d.get(k).paket;
            try {
                CharSequence nama = pm.getApplicationLabel(pm.getApplicationInfo(p, 0));
                v.setImageViewBitmap(R.id.widget_ikon, gambar(pm.getApplicationIcon(p)));
                v.setTextViewText(R.id.widget_ikon_nama, nama);
                v.setContentDescription(R.id.widget_ikon_akar, "Buka " + nama);
            } catch (PackageManager.NameNotFoundException e) {
                v.setImageViewResource(R.id.widget_ikon, android.R.drawable.sym_def_app_icon);
            }
            // data berbeda per paket supaya tiap ikon punya PendingIntent sendiri
            v.setOnClickPendingIntent(R.id.widget_ikon_akar, PendingIntent.getActivity(c, 40 + k, new Intent(c, BukaPintasan.class)
                    .setData(android.net.Uri.fromParts("paket", p, null)).putExtra("paket", p).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), kunci));
        }
        return v;
    }

    private static Bitmap gambar(Drawable d) {
        int s = 144;   // ikon 44dp tetap tajam di layar padat
        Bitmap b = Bitmap.createBitmap(s, s, Bitmap.Config.ARGB_8888);
        d.setBounds(0, 0, s, s);
        d.draw(new Canvas(b));
        return b;
    }
}
