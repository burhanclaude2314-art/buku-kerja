package id.bukukerja.app;

import android.annotation.SuppressLint;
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
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.recyclerview.widget.GridLayoutManager;
import androidx.recyclerview.widget.ItemTouchHelper;
import androidx.recyclerview.widget.RecyclerView;

import java.text.Collator;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Pilih aplikasi terpasang yang tampil sebagai ikon di widget Work Task, dan atur urutannya.
 * Dibuka dari menu ⋮ "Pintasan app" atau dari tombol + di widget.
 * Bagian "Di widget" tampil seperti di widget (5 kolom, ikon dan nama) dan diatur dengan tahan lalu geser;
 * pencarian hanya menyaring "Semua aplikasi".
 * Setiap ketukan dan setiap seretan yang dilepas langsung tersimpan dan menggambar ulang widget.
 */
public class PintasanApp extends Activity {
    private static class Aplikasi {
        final String paket, nama;
        Aplikasi(String paket, String nama) { this.paket = paket; this.nama = nama; }
    }

    private static final int JUDUL = 0, BARIS = 1, SEL = 2, KOLOM = 5;

    private final Map<String, Aplikasi> semua = new HashMap<>();
    private final List<Aplikasi> urutNama = new ArrayList<>();
    private final List<String> dipilih = new ArrayList<>();   // urutan di widget
    private final List<Object> isi = new ArrayList<>();       // String = judul bagian, Aplikasi = baris
    private final Map<String, Drawable> ikon = new HashMap<>();
    private RecyclerView.Adapter<RecyclerView.ViewHolder> adapter;
    private ItemTouchHelper seret;
    private TextView hitung, kosong;
    private String cari = "";
    private boolean dimuat;

    @Override
    protected void onCreate(Bundle simpanan) {
        super.onCreate(simpanan);
        setContentView(R.layout.pintasan_app);
        dipilih.addAll(WidgetTugas.aplikasi(getApplicationContext()));
        hitung = findViewById(R.id.pintasan_hitung);
        kosong = findViewById(R.id.pintasan_kosong);

        RecyclerView daftar = findViewById(R.id.pintasan_daftar);
        GridLayoutManager susunan = new GridLayoutManager(this, KOLOM);
        susunan.setSpanSizeLookup(new GridLayoutManager.SpanSizeLookup() {
            @Override public int getSpanSize(int i) { return indeksDipilih(i) < 0 ? KOLOM : 1; }   // hanya sel "Di widget" yang 5 kolom
        });
        daftar.setLayoutManager(susunan);
        adapter = new Penampil();
        daftar.setAdapter(adapter);
        seret = new ItemTouchHelper(new Seret());
        seret.attachToRecyclerView(daftar);

        ((EditText) findViewById(R.id.pintasan_cari)).addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) { }
            @Override public void afterTextChanged(Editable s) {
                cari = s.toString().trim().toLowerCase(Locale.ROOT);
                susun();
            }
        });
        findViewById(R.id.pintasan_selesai).setOnClickListener(v -> finish());
        tulisHitung();

        new Thread(() -> {
            List<Aplikasi> hasil = muat();
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                urutNama.addAll(hasil);
                for (Aplikasi a : hasil) semua.put(a.paket, a);
                // aplikasi yang sudah dihapus dari HP dibuang dari daftar widget
                if (dipilih.retainAll(semua.keySet())) simpan();
                dimuat = true;
                kosong.setText("Tidak ada aplikasi yang cocok");
                susun();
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

    /** Isi daftar: judul "Di widget" + yang dipilih sesuai urutan widget, lalu judul "Semua aplikasi" + sisanya. */
    @SuppressLint("NotifyDataSetChanged")
    private void susun() {
        isi.clear();
        if (dimuat) {
            if (!dipilih.isEmpty()) {
                isi.add(getString(R.string.di_widget));
                for (String p : dipilih) isi.add(semua.get(p));
            }
            List<Aplikasi> lain = new ArrayList<>();
            for (Aplikasi a : urutNama)
                if (!dipilih.contains(a.paket) && (cari.isEmpty() || a.nama.toLowerCase(Locale.ROOT).contains(cari))) lain.add(a);
            if (!lain.isEmpty()) {
                isi.add(getString(R.string.semua_aplikasi));
                isi.addAll(lain);
            }
        }
        kosong.setVisibility(isi.isEmpty() ? View.VISIBLE : View.GONE);
        adapter.notifyDataSetChanged();
    }

    private void pilih(String paket) {
        if (!dipilih.remove(paket)) dipilih.add(paket);
        simpan();
        susun();
        tulisHitung();
    }

    private void simpan() {
        WidgetTugas.simpanAplikasi(getApplicationContext(), dipilih);
    }

    private void tulisHitung() {
        hitung.setText(dipilih.isEmpty() ? "Ketuk aplikasi untuk memasangnya di widget Work Task."
                : dipilih.size() + " aplikasi di widget. Ketuk ikon untuk melepas, tahan lalu geser untuk mengatur urutan.");
    }

    /** Posisi baris di daftar sebagai indeks di dipilih, atau -1 bila bukan baris "Di widget". */
    private int indeksDipilih(int posisi) {
        int i = posisi - 1;   // posisi 0 = judul "Di widget"
        return i >= 0 && i < dipilih.size() && !dipilih.isEmpty() && isi.get(posisi) instanceof Aplikasi ? i : -1;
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

    private class Penampil extends RecyclerView.Adapter<RecyclerView.ViewHolder> {
        @Override public int getItemCount() { return isi.size(); }
        @Override public int getItemViewType(int i) { return isi.get(i) instanceof String ? JUDUL : indeksDipilih(i) >= 0 ? SEL : BARIS; }

        @NonNull
        @Override
        public RecyclerView.ViewHolder onCreateViewHolder(@NonNull ViewGroup induk, int jenis) {
            int tata = jenis == JUDUL ? R.layout.pintasan_judul : jenis == SEL ? R.layout.pintasan_sel : R.layout.pintasan_baris;
            View v = getLayoutInflater().inflate(tata, induk, false);
            RecyclerView.ViewHolder h = new RecyclerView.ViewHolder(v) { };
            if (jenis != JUDUL) v.setOnClickListener(x -> {
                int i = h.getBindingAdapterPosition();
                if (i != RecyclerView.NO_POSITION) pilih(((Aplikasi) isi.get(i)).paket);
            });
            return h;
        }

        @Override
        public void onBindViewHolder(@NonNull RecyclerView.ViewHolder h, int i) {
            Object o = isi.get(i);
            if (o instanceof String) {
                ((TextView) h.itemView).setText((String) o);
                return;
            }
            Aplikasi a = (Aplikasi) o;
            View v = h.itemView;
            ((ImageView) v.findViewById(R.id.pintasan_ikon)).setImageDrawable(ikonDari(a.paket));
            ((TextView) v.findViewById(R.id.pintasan_nama)).setText(a.nama);
            if (h.getItemViewType() == SEL) {
                v.setContentDescription("Di widget: " + a.nama + ". Ketuk untuk melepas, tahan lalu geser untuk memindah.");
                return;
            }
            ((ImageView) v.findViewById(R.id.pintasan_centang)).setImageResource(R.drawable.tugas_belum);
            v.findViewById(R.id.pintasan_geser).setVisibility(View.GONE);
            v.setContentDescription("Belum di widget: " + a.nama);
        }
    }

    /** Tahan lalu geser hanya di bagian "Di widget", ke segala arah seperti di widget; urutan tersimpan saat dilepas. */
    private class Seret extends ItemTouchHelper.Callback {
        private boolean berubah;

        @Override public boolean isLongPressDragEnabled() { return true; }
        @Override public boolean isItemViewSwipeEnabled() { return false; }
        @Override public void onSwiped(@NonNull RecyclerView.ViewHolder h, int arah) { }

        @Override
        public int getMovementFlags(@NonNull RecyclerView r, @NonNull RecyclerView.ViewHolder h) {
            return indeksDipilih(h.getBindingAdapterPosition()) < 0 ? 0 : makeMovementFlags(ItemTouchHelper.UP | ItemTouchHelper.DOWN | ItemTouchHelper.LEFT | ItemTouchHelper.RIGHT, 0);
        }

        @Override
        public boolean onMove(@NonNull RecyclerView r, @NonNull RecyclerView.ViewHolder h, @NonNull RecyclerView.ViewHolder tujuan) {
            int dari = h.getBindingAdapterPosition(), ke = tujuan.getBindingAdapterPosition();
            int a = indeksDipilih(dari), b = indeksDipilih(ke);
            if (a < 0 || b < 0) return false;   // tidak boleh keluar dari bagian "Di widget"
            dipilih.add(b, dipilih.remove(a));   // di grid target bisa tidak bersebelahan, jadi pindah, bukan tukar
            isi.add(ke, isi.remove(dari));
            adapter.notifyItemMoved(dari, ke);
            berubah = true;
            return true;
        }

        @Override
        public void onSelectedChanged(RecyclerView.ViewHolder h, int keadaan) {
            super.onSelectedChanged(h, keadaan);
            if (h != null && keadaan == ItemTouchHelper.ACTION_STATE_DRAG) {
                h.itemView.setTranslationZ(8 * getResources().getDisplayMetrics().density);
                h.itemView.setScaleX(1.12f);
                h.itemView.setScaleY(1.12f);
            }
        }

        @Override
        public void clearView(@NonNull RecyclerView r, @NonNull RecyclerView.ViewHolder h) {
            super.clearView(r, h);
            h.itemView.setTranslationZ(0);
            h.itemView.setScaleX(1f);
            h.itemView.setScaleY(1f);
            if (berubah) {
                berubah = false;
                simpan();
            }
        }
    }
}
