package id.bukukerja.app;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Paint;
import android.graphics.Typeface;
import android.os.Bundle;
import android.os.SystemClock;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Pop-up Work Task dari widget (bagian kertas diketuk), tanpa membuka aplikasi. Memakai salinan daftar di widget;
 * centang, task baru, dan ubahan teks masuk antrean yang diambil halaman saat aplikasi dibuka.
 * Ketuk = centang, ketuk 2x = centang kembali seperti semula lalu ubah teksnya.
 */
public class DaftarTugas extends Activity {
    private static final long KETUK_DUA = 350;
    private LinearLayout isi;
    private ScrollView gulung;
    private TextView hitung, kosong;
    private String ketukId;
    private long ketukJam;

    @Override
    protected void onCreate(Bundle simpanan) {
        super.onCreate(simpanan);
        setContentView(R.layout.daftar_tugas);
        isi = findViewById(R.id.daftar_isi);
        gulung = findViewById(R.id.daftar_gulung);
        hitung = findViewById(R.id.daftar_hitung);
        kosong = findViewById(R.id.daftar_kosong);
        EditText teks = findViewById(R.id.daftar_teks);
        teks.setOnEditorActionListener((v, aksi, tombol) -> {
            if (aksi != EditorInfo.IME_ACTION_DONE) return false;
            tambah(teks);
            return true;
        });
        findViewById(R.id.daftar_tambah).setOnClickListener(v -> tambah(teks));
    }

    @Override
    protected void onResume() {   // juga setelah pop-up ubah teks ditutup
        super.onResume();
        gambar();
    }

    private void tambah(EditText teks) {
        String t = teks.getText().toString().trim();
        if (t.isEmpty()) {
            teks.setError("Tulis task-nya dulu");
            return;
        }
        WidgetTugas.tambah(getApplicationContext(), t);
        teks.setText("");
        gambar();
        gulung.post(() -> gulung.fullScroll(View.FOCUS_DOWN));
    }

    private void gambar() {
        JSONArray d = WidgetTugas.daftar(getApplicationContext());
        int n = 0;
        isi.removeAllViews();
        for (int i = 0; i < d.length(); i++) {
            JSONObject t = d.optJSONObject(i);
            if (t == null) continue;
            if (t.optBoolean("selesai")) n++;
            isi.addView(baris(t));
        }
        hitung.setText(d.length() == 0 ? "" : n + " dari " + d.length() + " selesai");
        boolean ada = d.length() > 0;
        gulung.setVisibility(ada ? View.VISIBLE : View.GONE);
        kosong.setVisibility(ada ? View.GONE : View.VISIBLE);
        kosong.setText(WidgetTugas.dimuat(getApplicationContext())
                ? "Belum ada task. Tulis yang pertama di bawah." : "Buka aplikasi sekali supaya task-nya tampil di sini.");
    }

    private View baris(JSONObject t) {
        String id = t.optString("id"), teks = t.optString("teks");
        boolean beres = t.optBoolean("selesai");
        float dp = getResources().getDisplayMetrics().density;
        LinearLayout b = new LinearLayout(this);
        b.setOrientation(LinearLayout.HORIZONTAL);
        b.setGravity(Gravity.TOP);
        b.setMinimumHeight(Math.round(36 * dp));
        b.setPadding(Math.round(2 * dp), Math.round(7 * dp), Math.round(8 * dp), Math.round(6 * dp));
        b.setBackgroundResource(R.drawable.daftar_garis);
        ImageView c = new ImageView(this);
        c.setImageResource(beres ? R.drawable.tugas_selesai : R.drawable.tugas_belum);
        c.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
        LinearLayout.LayoutParams pc = new LinearLayout.LayoutParams(Math.round(20 * dp), Math.round(20 * dp));
        pc.topMargin = Math.round(1 * dp);
        b.addView(c, pc);
        TextView x = new TextView(this);
        x.setText(teks);
        x.setTypeface(Typeface.SERIF);
        x.setTextSize(TypedValue.COMPLEX_UNIT_SP, 14);   // sama dengan task di aplikasi: 14px, tinggi baris 22px
        x.setLineSpacing(Math.round(3 * dp), 1);
        x.setTextColor(beres ? 0xFF667085 : 0xFF1F2D47);
        x.setPaintFlags(x.getPaintFlags() | (beres ? Paint.STRIKE_THRU_TEXT_FLAG : 0));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1);
        p.setMarginStart(Math.round(12 * dp));
        b.addView(x, p);
        b.setContentDescription((beres ? "Selesai: " : "Belum: ") + teks);
        b.setOnClickListener(v -> ketuk(id, teks, beres));
        return b;
    }

    private void ketuk(String id, String teks, boolean beres) {
        long kini = SystemClock.elapsedRealtime();
        boolean dua = id.equals(ketukId) && kini - ketukJam < KETUK_DUA;
        ketukId = dua ? null : id;
        ketukJam = kini;
        WidgetTugas.centang(getApplicationContext(), id, !beres);
        int y = gulung.getScrollY();
        gambar();
        gulung.post(() -> gulung.scrollTo(0, y));
        if (dua) startActivity(new Intent(this, TambahTugas.class).putExtra("id", id).putExtra("teks", teks));
    }
}
