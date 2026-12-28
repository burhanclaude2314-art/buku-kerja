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
import android.widget.HorizontalScrollView;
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
 * "catatan": catatan milik widget sendiri, tidak ikut buku mana pun. Bisa lebih dari satu: deretan judul di atas digeser menyamping,
 * diketuk = buka, ditahan = ganti judul atau hapus.
 * Pop-up selalu dibuka pada catatan bawaan "Catatan" (id "").
 */
public class PopupReferensi extends Activity {
    private TextView baca;
    private EditText tulis;
    private ScrollView gulung;
    private HorizontalScrollView gulungJudul;
    private LinearLayout deretJudul;
    private boolean perluGeser;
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
        gulungJudul = findViewById(R.id.catatan_gulung);
        deretJudul = findViewById(R.id.catatan_judul);
        gulungJudul.addOnLayoutChangeListener((v, a, b, c, d, e, f, g, h) -> geserKeJudul());
        if (sendiri) {
            String lama = simpanan == null ? null : simpanan.getString("id");   // layar diputar: tetap di catatan yang sama
            if (lama != null && WidgetTugas.judulCatatan(getApplicationContext(), lama) != null) id = lama;
            tulis.setHint(R.string.bebas_contoh);
            findViewById(R.id.referensi_judul).setVisibility(View.GONE);
            findViewById(R.id.catatan_deret).setVisibility(View.VISIBLE);
            findViewById(R.id.catatan_tambah).setOnClickListener(v -> tanyaJudul(null, ""));
            tampilJudul();
        }
        TextView buku = findViewById(R.id.referensi_buku);
        if (sendiri) buku.setVisibility(View.GONE);   // tidak ikut buku mana pun
        else buku.setText(WidgetTugas.tempelJudul(getApplicationContext()));
        String isi = isiTersimpan();
        tulis.setText(isi);
        tampilBaca(isi);
        ubah.setOnClickListener(v -> { if (menulis) simpan(); else mulaiTulis(-1); });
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

    /* ---- deretan judul catatan ---- */

    private int px(int dp) { return Math.round(dp * getResources().getDisplayMetrics().density); }

    private void buka(String idBaru) {
        if (menulis) {   // tulisan di catatan lama disimpan dulu
            simpan();
            getSystemService(android.view.inputmethod.InputMethodManager.class).hideSoftInputFromWindow(tulis.getWindowToken(), 0);
        }
        id = idBaru;
        String isi = isiTersimpan();
        tulis.setText(isi);
        tampilJudul();
        tampilBaca(isi);
        gulung.scrollTo(0, 0);
    }

    private void tampilJudul() {
        perluGeser = true;
        deretJudul.removeAllViews();
        tambahJudul("", getString(R.string.catatan));
        JSONArray d = WidgetTugas.catatanLain(getApplicationContext());
        for (int i = 0; i < d.length(); i++) {
            JSONObject t = d.optJSONObject(i);
            if (t != null) tambahJudul(t.optString("id"), t.optString("judul"));
        }
    }

    /** Judul yang dibuka selalu terlihat, dengan sedikit judul di sebelahnya. Dipanggil setelah deretan selesai ditata. */
    private void geserKeJudul() {
        int lebar = gulungJudul.getWidth(), x = gulungJudul.getScrollX(), sela = px(28);
        if (!perluGeser || lebar == 0) return;
        perluGeser = false;
        for (int i = 0; i < deretJudul.getChildCount(); i++) {
            View t = deretJudul.getChildAt(i);
            if (!t.isSelected()) continue;
            x = Math.max(x, t.getRight() + sela - lebar);
            gulungJudul.scrollTo(Math.min(x, Math.max(0, t.getLeft() - sela)), 0);
        }
    }

    private void tambahJudul(String idJudul, String nama) {
        boolean dibuka = idJudul.equals(id);
        TextView x = new TextView(this);
        x.setText(nama);
        x.setTypeface(Typeface.SERIF, dibuka ? Typeface.BOLD : Typeface.NORMAL);
        x.setTextSize(TypedValue.COMPLEX_UNIT_SP, 16);
        x.setTextColor(0xFF1F2D47);
        x.setSingleLine(true);
        x.setEllipsize(TextUtils.TruncateAt.END);
        x.setMaxWidth(px(180));
        x.setMinWidth(px(48));
        x.setGravity(Gravity.CENTER);
        x.setPadding(px(10), 0, px(10), 0);
        x.setBackgroundResource(R.drawable.catatan_garis);
        x.setSelected(dibuka);   // garis bawah
        x.setOnClickListener(v -> { if (!dibuka) buka(idJudul); });
        if (!idJudul.isEmpty()) x.setOnLongClickListener(v -> {   // catatan bawaan tidak bisa diganti nama atau dihapus
            PopupMenu p = new PopupMenu(this, x);
            p.getMenu().add(0, 1, 0, R.string.ganti_judul);
            p.getMenu().add(0, 2, 1, R.string.hapus);
            p.setOnMenuItemClickListener(i -> {
                if (i.getItemId() == 1) tanyaJudul(idJudul, nama); else tanyaHapus(idJudul, nama);
                return true;
            });
            p.show();
            return true;
        });
        deretJudul.addView(x, new LinearLayout.LayoutParams(LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.MATCH_PARENT));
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
            }
        });
    }

    private void tanyaHapus(String idBaris, String nama) {
        new AlertDialog.Builder(this).setTitle(getString(R.string.hapus_catatan, nama)).setMessage(R.string.hapus_catatan_ket)
                .setNegativeButton(R.string.batal, null)
                .setPositiveButton(R.string.hapus, (d, w) -> {
                    WidgetTugas.hapusCatatan(getApplicationContext(), idBaris);
                    if (idBaris.equals(id)) {
                        menulis = false;   // tulisannya ikut terhapus
                        buka("");
                    } else tampilJudul();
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
