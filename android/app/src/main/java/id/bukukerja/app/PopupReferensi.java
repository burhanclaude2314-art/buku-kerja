package id.bukukerja.app;

import android.app.Activity;
import android.os.Bundle;
import android.text.method.LinkMovementMethod;
import android.text.util.Linkify;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Pop-up Referensi atau Catatan bebas dari widget (extra "jenis"), tanpa membuka aplikasi. Isinya salinan tulisan
 * buku yang terakhir dibuka (dikirim halaman lewat Jembatan.simpanTempel). Ubahan disimpan ke antrean dan diambil
 * halaman saat aplikasi dibuka.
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
        if (!WidgetTugas.jenisSah(jenis)) jenis = "referensi";
        boolean bebas = "bebas".equals(jenis);
        ((TextView) findViewById(R.id.referensi_judul)).setText(bebas ? R.string.catatan_bebas : R.string.referensi);
        if (bebas) tulis.setHint(R.string.bebas_contoh);
        String judul = WidgetTugas.tempelJudul(getApplicationContext());
        ((TextView) findViewById(R.id.referensi_buku)).setText(judul.isEmpty() ? "" : judul);
        String isi = WidgetTugas.tempelIsi(getApplicationContext(), jenis);
        tulis.setText(isi);
        tampilBaca(isi);
        ubah.setOnClickListener(v -> { if (menulis) simpan(); else mulaiTulis(); });
        findViewById(R.id.referensi_tutup).setOnClickListener(v -> { if (menulis) simpan(); finish(); });
    }

    private void tampilBaca(String isi) {
        menulis = false;
        baca.setText(isi.trim().isEmpty() ? getString("bebas".equals(jenis) ? R.string.bebas_kosong : R.string.referensi_kosong) : isi);
        Linkify.addLinks(baca, Linkify.WEB_URLS);   // link bisa diketuk, dibuka di browser
        baca.setMovementMethod(LinkMovementMethod.getInstance());
        gulung.setVisibility(View.VISIBLE);
        tulis.setVisibility(View.GONE);
        ubah.setText(R.string.ubah);
    }

    private void mulaiTulis() {
        menulis = true;
        gulung.setVisibility(View.GONE);
        tulis.setVisibility(View.VISIBLE);
        tulis.requestFocus();
        tulis.setSelection(tulis.length());
        getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        ubah.setText(R.string.simpan);
    }

    private void simpan() {
        String isi = tulis.getText().toString();
        if (!isi.equals(WidgetTugas.tempelIsi(getApplicationContext(), jenis))) WidgetTugas.ubahTempel(getApplicationContext(), jenis, isi);
        tampilBaca(isi);
    }

    @Override
    protected void onPause() {   // ditutup dengan tombol kembali atau ketuk di luar: tulisannya tetap tersimpan
        super.onPause();
        if (menulis) {
            String isi = tulis.getText().toString();
            if (!isi.equals(WidgetTugas.tempelIsi(getApplicationContext(), jenis))) WidgetTugas.ubahTempel(getApplicationContext(), jenis, isi);
        }
    }
}
