package id.bukukerja.app;

import android.app.Activity;
import android.os.Bundle;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;

/** Pop-up kecil dari widget untuk menambah satu task tanpa membuka aplikasi. */
public class TambahTugas extends Activity {
    @Override
    protected void onCreate(Bundle simpanan) {
        super.onCreate(simpanan);
        setContentView(R.layout.tambah_tugas);
        EditText teks = findViewById(R.id.tambah_teks);
        teks.setOnEditorActionListener((v, aksi, tombol) -> {
            if (aksi != EditorInfo.IME_ACTION_DONE) return false;
            tambah(teks);
            return true;
        });
        findViewById(R.id.tambah_ya).setOnClickListener(v -> tambah(teks));
        findViewById(R.id.tambah_batal).setOnClickListener(v -> finish());
        teks.requestFocus();
    }

    private void tambah(EditText teks) {
        String isi = teks.getText().toString().trim();
        if (isi.isEmpty()) {
            teks.setError("Tulis task-nya dulu");
            return;
        }
        WidgetTugas.tambah(getApplicationContext(), isi);
        finish();
    }
}
