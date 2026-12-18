package id.bukukerja.app;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.view.inputmethod.InputMethodManager;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

/**
 * Grup pintasan di widget diketuk: isinya tampil sebagai pop-up di layar utama, seperti folder di layar utama HP.
 * Ketuk ikon = buka aplikasinya. Ketuk nama grup untuk mengubahnya; tersimpan saat pop-up ditutup.
 */
public class PopupGrup extends Activity {
    private static final int KOLOM = 4;
    private WidgetTugas.Pintasan grup;
    private EditText nama;

    @Override
    protected void onCreate(Bundle simpanan) {
        super.onCreate(simpanan);
        grup = WidgetTugas.grup(this, String.valueOf(getIntent().getStringExtra("grup")));
        if (grup == null || grup.isi.isEmpty()) {
            Toast.makeText(this, "Grup ini sudah tidak ada.", Toast.LENGTH_SHORT).show();
            finish();
            return;
        }
        setContentView(R.layout.popup_grup);
        nama = findViewById(R.id.grup_nama);
        nama.setText(grup.nama);
        nama.setOnEditorActionListener((v, aksi, e) -> {
            if (aksi == EditorInfo.IME_ACTION_DONE || (e != null && e.getKeyCode() == KeyEvent.KEYCODE_ENTER)) {
                nama.clearFocus();
                ((InputMethodManager) getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(nama.getWindowToken(), 0);
                simpanNama();
                return true;
            }
            return false;
        });

        PackageManager pm = getPackageManager();
        RecyclerView daftar = findViewById(R.id.grup_daftar);
        daftar.setLayoutManager(new GridLayoutManager(this, Math.min(KOLOM, Math.max(3, grup.isi.size()))));
        daftar.setAdapter(new RecyclerView.Adapter<RecyclerView.ViewHolder>() {
            @Override public int getItemCount() { return grup.isi.size(); }

            @NonNull
            @Override
            public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup induk, int jenis) {
                View v = getLayoutInflater().inflate(R.layout.pintasan_sel, induk, false);
                RecyclerView.ViewHolder h = new RecyclerView.ViewHolder(v) { };
                v.setOnClickListener(x -> {
                    int i = h.getBindingAdapterPosition();
                    if (i != RecyclerView.NO_POSITION) buka(grup.isi.get(i));
                });
                return h;
            }

            @Override
            public void onBindViewHolder(@NonNull RecyclerView.ViewHolder h, int i) {
                String p = grup.isi.get(i);
                CharSequence label = p;
                try {
                    label = pm.getApplicationLabel(pm.getApplicationInfo(p, 0));
                    ((ImageView) h.itemView.findViewById(R.id.pintasan_ikon)).setImageDrawable(pm.getApplicationIcon(p));
                } catch (PackageManager.NameNotFoundException e) {
                    ((ImageView) h.itemView.findViewById(R.id.pintasan_ikon)).setImageDrawable(pm.getDefaultActivityIcon());
                }
                ((TextView) h.itemView.findViewById(R.id.pintasan_nama)).setText(label);
                h.itemView.setContentDescription("Buka " + label);
            }
        });
    }

    private void buka(String paket) {
        Intent i = getPackageManager().getLaunchIntentForPackage(paket);
        if (i != null) startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        else Toast.makeText(this, "Aplikasi ini sudah tidak terpasang.", Toast.LENGTH_SHORT).show();
        finish();
    }

    private void simpanNama() {
        if (grup == null || nama == null) return;
        String baru = nama.getText().toString().trim();
        if (baru.isEmpty() || baru.equals(grup.nama)) return;
        grup.nama = baru;
        WidgetTugas.ubahNamaGrup(getApplicationContext(), grup.id, baru);
    }

    @Override
    protected void onPause() {
        super.onPause();
        simpanNama();
    }
}
