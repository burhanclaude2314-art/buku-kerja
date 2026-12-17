package id.bukukerja.app;

import android.app.Activity;
import android.os.Bundle;
import android.text.method.LinkMovementMethod;
import android.text.util.Linkify;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Pop-up dari widget tanpa membuka aplikasi (extra "jenis").
 * "referensi": salinan Referensi buku yang terakhir dibuka (dikirim halaman lewat Jembatan.simpanTempel); ubahan disimpan
 * ke antrean dan diambil halaman saat aplikasi dibuka.
 * "catatan": catatan milik widget sendiri, tidak ikut buku mana pun.
 */
public class PopupReferensi extends Activity {
    private TextView baca;
    private EditText tulis;
    private ScrollView gulung;
    private Button ubah;
    private boolean menulis;
    private String jenis;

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
        ((TextView) findViewById(R.id.referensi_judul)).setText(sendiri ? R.string.catatan : R.string.referensi);
        if (sendiri) tulis.setHint(R.string.bebas_contoh);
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
        return sendiri() ? WidgetTugas.catatan(getApplicationContext()) : WidgetTugas.tempelIsi(getApplicationContext(), jenis);
    }

    private void simpanIsi(String isi) {
        if (isi.equals(isiTersimpan())) return;
        if (sendiri()) WidgetTugas.simpanCatatan(getApplicationContext(), isi);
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
