package id.bukukerja.app;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.ListView;
import android.widget.TextView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pilih aplikasi terpasang yang tampil sebagai ikon di widget Work Task.
 * Dibuka dari menu ⋮ "Pintasan app" atau dari tombol + di widget. Setiap ketukan langsung tersimpan.
 */
public class PintasanApp extends Activity {
    private static class Aplikasi {
        final String paket, nama;
        Aplikasi(String paket, String nama) { this.paket = paket; this.nama = nama; }
    }

    private final List<Aplikasi> semua = new ArrayList<>(), tampil = new ArrayList<>();
    private final List<String> dipilih = new ArrayList<>();
    private final Map<String, Drawable> ikon = new HashMap<>();
    private BaseAdapter adapter;
    private TextView hitung;
    private String cari = "";

    @Override
    protected void onCreate(Bundle simpanan) {
        super.onCreate(simpanan);
        setContentView(R.layout.pintasan_app);
        dipilih.addAll(WidgetTugas.aplikasi(getApplicationContext()));
        hitung = findViewById(R.id.pintasan_hitung);

        ListView daftar = findViewById(R.id.pintasan_daftar);
        daftar.setEmptyView(findViewById(R.id.pintasan_kosong));
        adapter = new BaseAdapter() {
            @Override public int getCount() { return tampil.size(); }
            @Override public Object getItem(int i) { return tampil.get(i); }
            @Override public long getItemId(int i) { return i; }

            @Override
            public View getView(int i, View v, ViewGroup induk) {
                if (v == null) v = getLayoutInflater().inflate(R.layout.pintasan_baris, induk, false);
                Aplikasi a = tampil.get(i);
                boolean ya = dipilih.contains(a.paket);
                ((ImageView) v.findViewById(R.id.pintasan_ikon)).setImageDrawable(ikonDari(a.paket));
                ((TextView) v.findViewById(R.id.pintasan_nama)).setText(a.nama);
                ((ImageView) v.findViewById(R.id.pintasan_centang)).setImageResource(ya ? R.drawable.tugas_selesai : R.drawable.tugas_belum);
                v.setContentDescription((ya ? "Ada di widget: " : "Belum di widget: ") + a.nama);
                return v;
            }
        };
        daftar.setAdapter(adapter);
        daftar.setOnItemClickListener((p, v, i, id) -> pilih(tampil.get(i).paket));

        ((EditText) findViewById(R.id.pintasan_cari)).addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                cari = s.toString().trim().toLowerCase(Locale.ROOT);
                saring();
            }
        });
        findViewById(R.id.pintasan_selesai).setOnClickListener(v -> finish());
        tulisHitung();

        new Thread(() -> {
            List<Aplikasi> hasil = muat();
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                semua.addAll(hasil);
                ((TextView) findViewById(R.id.pintasan_kosong)).setText("Tidak ada aplikasi yang cocok");
                saring();
            });
        }, "muat-aplikasi").start();
    }

    /** Semua aplikasi yang punya ikon di launcher, urut nama. */
    private List<Aplikasi> muat() {
        PackageManager pm = getPackageManager();
        List<ResolveInfo> r = pm.queryIntentActivities(new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
        List<Aplikasi> hasil = new ArrayList<>();
        Set<String> ada = new HashSet<>();
        for (ResolveInfo x : r) {
            String p = x.activityInfo.packageName;
            if (p.equals(getPackageName()) || !ada.add(p)) continue;
            hasil.add(new Aplikasi(p, String.valueOf(x.loadLabel(pm))));
        }
        Collator urut = Collator.getInstance();
        hasil.sort((a, b) -> urut.compare(a.nama, b.nama));
        return hasil;
    }

    /** Yang sudah ada di widget di atas, sesuai urutan di widget; sisanya urut nama. */
    private void saring() {
        tampil.clear();
        for (String p : dipilih)
            for (Aplikasi a : semua) if (a.paket.equals(p) && cocok(a)) tampil.add(a);
        for (Aplikasi a : semua) if (!dipilih.contains(a.paket) && cocok(a)) tampil.add(a);
        adapter.notifyDataSetChanged();
    }

    private boolean cocok(Aplikasi a) {
        return cari.isEmpty() || a.nama.toLowerCase(Locale.ROOT).contains(cari);
    }

    private void pilih(String paket) {
        if (!dipilih.remove(paket)) dipilih.add(paket);
        WidgetTugas.simpanAplikasi(getApplicationContext(), dipilih);
        adapter.notifyDataSetChanged();   // urutan baris tidak diubah supaya baris tidak melompat saat diketuk
        tulisHitung();
    }

    private void tulisHitung() {
        hitung.setText(dipilih.isEmpty() ? "Ketuk aplikasi untuk memasangnya di widget Work Task."
                : dipilih.size() + " aplikasi di widget. Ketuk lagi untuk melepas.");
    }

    private Drawable ikonDari(String paket) {
        Drawable d = ikon.get(paket);
        if (d == null) {
            try {
                d = getPackageManager().getApplicationIcon(paket);
            } catch (PackageManager.NameNotFoundException e) {
                d = getPackageManager().getDefaultActivityIcon();
            }
            ikon.put(paket, d);
        }
        return d;
    }
}
