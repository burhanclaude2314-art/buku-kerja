package id.bukukerja.app;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Typeface;
import android.os.Bundle;
import android.text.InputType;
import android.text.TextUtils;
import android.text.method.LinkMovementMethod;
import android.text.util.Linkify;
import android.util.TypedValue;
import android.view.GestureDetector;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Pop-up dari widget tanpa membuka aplikasi (extra "jenis").
 * "referensi": salinan Referensi buku yang terakhir dibuka (dikirim halaman lewat Jembatan.simpanTempel); ubahan disimpan
 * ke antrean dan diambil halaman saat aplikasi dibuka.
 * "catatan": catatan milik widget sendiri, tidak ikut buku mana pun. Bisa lebih dari satu: judul di atas diketuk = daftar judul.
 * Pop-up selalu dibuka pada catatan bawaan "Catatan" (id "").
 */
public class PopupReferensi extends Activity {
    private TextView baca, judul;
    private EditText tulis;
    private ScrollView gulung, gulungJudul;
    private LinearLayout daftarJudul;
    private Button ubah;
    private boolean menulis;
    private String jenis, id = "";   // id = catatan yang sedang tampil

    @Override
    protected void onCreate(Bundle simpanan) {
        super.onCreate(simpanan);
        setContentView(R.layout.popup_referensi);
        baca = findViewById(R.id.referensi_baca);
        tulis = findViewById(R.id.referensi_tulis);
        gulung = findViewById(R.id.referensi_gulung);
        ubah = findViewById(R.id.referensi_ubah);
        jenis = getIntent().getStringExtra("jenis");
        if (!"catatan".equals(jenis)) jenis = "referensi";
        boolean sendiri = sendiri();
        judul = findViewById(R.id.referensi_judul);
        gulungJudul = findViewById(R.id.catatan_gulung);
        daftarJudul = findViewById(R.id.catatan_daftar);
        judul.setText(R.string.referensi);
        if (sendiri) {
            String lama = simpanan == null ? null : simpanan.getString("id");   // layar diputar: tetap di catatan yang sama
            if (lama != null && WidgetTugas.judulCatatan(getApplicationContext(), lama) != null) id = lama;
            tulis.setHint(R.string.bebas_contoh);
            judul.setMinHeight(px(44));
            judul.setCompoundDrawablesRelativeWithIntrinsicBounds(0, 0, R.drawable.catatan_panah, 0);
            judul.setOnClickListener(v -> { if (memilih()) buka(id); else tampilDaftar(); });
            tampilJudul();
        }
        TextView buku = findViewById(R.id.referensi_buku);
        if (sendiri) buku.setVisibility(View.GONE);   // tidak ikut buku mana pun
        else buku.setText(WidgetTugas.tempelJudul(getApplicationContext()));
        String isi = isiTersimpan();
        tulis.setText(isi);
        tampilBaca(isi);
        ubah.setOnClickListener(v -> { if (memilih()) tanyaJudul(null, ""); else if (menulis) simpan(); else mulaiTulis(-1); });
        // ketuk 2x di tulisan = mulai menulis, kursor di tempat yang diketuk. Ketukan biasa tetap membuka link
        GestureDetector ketuk = new GestureDetector(this, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onDoubleTap(MotionEvent e) {
                boolean kosong = tulis.length() == 0;
                mulaiTulis(kosong ? -1 : baca.getOffsetForPosition(e.getX(), e.getY()));
                return true;
            }
        });
        baca.setOnTouchListener((v, e) -> ketuk.onTouchEvent(e));
        findViewById(R.id.referensi_tutup).setOnClickListener(v -> { if (menulis) simpan(); finish(); });
    }

    /* ---- daftar judul catatan ---- */

    private int px(int dp) { return Math.round(dp * getResources().getDisplayMetrics().density); }

    private boolean memilih() { return gulungJudul.getVisibility() == View.VISIBLE; }

    private void tampilJudul() {
        String j = WidgetTugas.judulCatatan(getApplicationContext(), id);
        judul.setText(j == null ? getString(R.string.catatan) : j);
        judul.setContentDescription(judul.getText() + ", " + getString(R.string.catatan_pilih));
    }

    private void buka(String idBaru) {
        id = idBaru;
        String isi = isiTersimpan();
        tulis.setText(isi);
        gulungJudul.setVisibility(View.GONE);
        tampilJudul();
        tampilBaca(isi);
        gulung.scrollTo(0, 0);
    }

    private void tampilDaftar() {
        if (menulis) {
            simpan();
            getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(tulis.getWindowToken(), 0);
        }
        daftarJudul.removeAllViews();
        daftarJudul.addView(barisJudul("", getString(R.string.catatan)));
        JSONArray d = WidgetTugas.catatanLain(getApplicationContext());
        for (int i = 0; i < d.length(); i++) {
            JSONObject t = d.optJSONObject(i);
            if (t != null) daftarJudul.addView(barisJudul(t.optString("id"), t.optString("judul")));
        }
        gulung.setVisibility(View.GONE);
        tulis.setVisibility(View.GONE);
        gulungJudul.setVisibility(View.VISIBLE);
        ubah.setText(R.string.catatan_baru);
    }

    private View barisJudul(String idBaris, String nama) {
        LinearLayout b = new LinearLayout(this);
        b.setGravity(Gravity.CENTER_VERTICAL);
        b.setBackgroundResource(R.drawable.catatan_garis);
        TextView x = new TextView(this);
        x.setText(nama);
        x.setTypeface(Typeface.SERIF, idBaris.equals(id) ? Typeface.BOLD : Typeface.NORMAL);   // tebal = sedang dibuka
        x.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15);
        x.setTextColor(0xFF1F2D47);
        x.setSingleLine(true);
        x.setEllipsize(TextUtils.TruncateAt.END);
        x.setGravity(Gravity.CENTER_VERTICAL);
        x.setMinHeight(px(48));
        x.setOnClickListener(v -> buka(idBaris));
        b.addView(x, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1));
        if (idBaris.isEmpty()) return b;   // catatan bawaan tidak bisa diganti nama atau dihapus
        TextView m = new TextView(this);
        m.setText("⋮");
        m.setTextSize(TypedValue.COMPLEX_UNIT_SP, 20);
        m.setTextColor(0xFF1F2D47);
        m.setGravity(Gravity.CENTER);
        m.setContentDescription("Menu " + nama);
        m.setOnClickListener(v -> {
            PopupMenu p = new PopupMenu(this, m);
            p.getMenu().add(0, 1, 0, R.string.ganti_judul);
            p.getMenu().add(0, 2, 1, R.string.hapus);
            p.setOnMenuItemClickListener(i -> {
                if (i.getItemId() == 1) tanyaJudul(idBaris, nama); else tanyaHapus(idBaris, nama);
                return true;
            });
            p.show();
        });
        b.addView(m, new LinearLayout.LayoutParams(px(48), px(48)));
        return b;
    }

    /** idBaris null = catatan baru, langsung dibuka untuk ditulis. */
    private void tanyaJudul(String idBaris, String nama) {
        EditText e = new EditText(this);
        e.setHint(R.string.judul_catatan);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(60)});
        e.setText(nama);
        e.setSelection(e.length());
        FrameLayout k = new FrameLayout(this);
        k.setPadding(px(20), px(8), px(20), 0);
        k.addView(e);
        AlertDialog a = new AlertDialog.Builder(this)
                .setTitle(idBaris == null ? R.string.catatan_baru : R.string.ganti_judul)
                .setView(k).setPositiveButton(R.string.simpan, null).setNegativeButton(R.string.batal, null).create();
        a.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        a.show();
        a.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String j = e.getText().toString().trim();
            if (j.isEmpty()) {
                e.setError(getString(R.string.judul_kosong));
                return;
            }
            a.dismiss();
            if (idBaris == null) {
                buka(WidgetTugas.buatCatatan(getApplicationContext(), j));
                mulaiTulis(-1);
            } else {
                WidgetTugas.namaiCatatan(getApplicationContext(), idBaris, j);
                tampilJudul();
                tampilDaftar();
            }
        });
    }

    private void tanyaHapus(String idBaris, String nama) {
        new AlertDialog.Builder(this).setTitle(getString(R.string.hapus_catatan, nama)).setMessage(R.string.hapus_catatan_ket)
                .setNegativeButton(R.string.batal, null)
                .setPositiveButton(R.string.hapus, (d, w) -> {
                    WidgetTugas.hapusCatatan(getApplicationContext(), idBaris);
                    if (idBaris.equals(id)) id = "";
                    tampilJudul();
                    tampilDaftar();
                }).show();
    }

    @Override
    protected void onSaveInstanceState(Bundle b) {
        super.onSaveInstanceState(b);
        b.putString("id", id);
    }

    private void tampilBaca(String isi) {
        menulis = false;
        baca.setText(isi.trim().isEmpty() ? getString(sendiri() ? R.string.bebas_kosong : R.string.referensi_kosong) : isi);
        Linkify.addLinks(baca, Linkify.WEB_URLS);   // link bisa diketuk, dibuka di browser
        baca.setMovementMethod(LinkMovementMethod.getInstance());
        gulung.setVisibility(View.VISIBLE);
        tulis.setVisibility(View.GONE);
        ubah.setText(R.string.ubah);
    }

    private void mulaiTulis(int kursor) {
        menulis = true;
        gulung.setVisibility(View.GONE);
        tulis.setVisibility(View.VISIBLE);
        tulis.requestFocus();
        tulis.setSelection(kursor < 0 || kursor > tulis.length() ? tulis.length() : kursor);
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        ubah.setText(R.string.simpan);
    }

    private boolean sendiri() { return "catatan".equals(jenis); }

    private String isiTersimpan() {
        return sendiri() ? WidgetTugas.catatan(getApplicationContext(), id) : WidgetTugas.tempelIsi(getApplicationContext(), jenis);
    }

    private void simpanIsi(String isi) {
        if (isi.equals(isiTersimpan())) return;
        if (sendiri()) WidgetTugas.simpanCatatan(getApplicationContext(), id, isi);
        else WidgetTugas.ubahTempel(getApplicationContext(), jenis, isi);
    }

    private void simpan() {
        String isi = tulis.getText().toString();
        simpanIsi(isi);
        tampilBaca(isi);
    }

    @Override
    protected void onPause() {   // ditutup dengan tombol kembali atau ketuk di luar: tulisannya tetap tersimpan
        super.onPause();
        if (menulis) simpanIsi(tulis.getText().toString());
    }
}
