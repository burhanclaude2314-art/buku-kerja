package id.bukukerja.app;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Canvas;
import android.graphics.drawable.BitmapDrawable;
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
import android.widget.LinearLayout;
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
 * Ikon yang dijatuhkan di atas ikon lain menjadi grup, seperti folder di layar utama HP; ketuk grup untuk mengubah nama dan isinya.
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
    private final List<WidgetTugas.Pintasan> dipilih = new ArrayList<>();   // urutan di widget: aplikasi atau grup
    private final List<Object> isi = new ArrayList<>();   // String = judul bagian, Pintasan = sel "Di widget", Aplikasi = baris "Semua aplikasi"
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
        dipilih.addAll(WidgetTugas.pintasan(getApplicationContext()));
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
                if (rapikan()) simpan();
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
                isi.addAll(dipilih);
            }
            List<Aplikasi> lain = new ArrayList<>();
            for (Aplikasi a : urutNama)
                if (!diWidget(a.paket) && (cari.isEmpty() || a.nama.toLowerCase(Locale.ROOT).contains(cari))) lain.add(a);
            if (!lain.isEmpty()) {
                isi.add(getString(R.string.semua_aplikasi));
                isi.addAll(lain);
            }
        }
        kosong.setVisibility(isi.isEmpty() ? View.VISIBLE : View.GONE);
        adapter.notifyDataSetChanged();
    }

    /** Aplikasi ini sudah ada di widget, sendiri atau di dalam grup. */
    private boolean diWidget(String paket) {
        for (WidgetTugas.Pintasan p : dipilih) if (p.grup() ? p.isi.contains(paket) : p.paket.equals(paket)) return true;
        return false;
    }

    /** Buang aplikasi yang sudah dihapus dari HP; grup yang tinggal 1 aplikasi menjadi aplikasi itu, grup kosong dibuang. */
    private boolean rapikan() {
        boolean berubah = false;
        for (int i = dipilih.size() - 1; i >= 0; i--) {
            WidgetTugas.Pintasan p = dipilih.get(i);
            if (!p.grup()) {
                if (!semua.containsKey(p.paket)) { dipilih.remove(i); berubah = true; }
                continue;
            }
            if (p.isi.retainAll(semua.keySet())) berubah = true;
            if (p.isi.size() <= 1) {
                dipilih.remove(i);
                if (p.isi.size() == 1) dipilih.add(i, new WidgetTugas.Pintasan(p.isi.get(0)));
                berubah = true;
            }
        }
        return berubah;
    }

    /** Ketuk aplikasi di "Semua aplikasi" = pasang di akhir widget; ketuk aplikasi di "Di widget" = lepas. */
    private void pilih(Object o) {
        if (o instanceof Aplikasi) dipilih.add(new WidgetTugas.Pintasan(((Aplikasi) o).paket));
        else if (((WidgetTugas.Pintasan) o).grup()) { aturGrup((WidgetTugas.Pintasan) o); return; }
        else dipilih.remove(o);
        simpan();
        susun();
        tulisHitung();
    }

    private void simpan() {
        WidgetTugas.simpanPintasan(getApplicationContext(), dipilih);
    }

    private void tulisHitung() {
        hitung.setText(dipilih.isEmpty() ? "Ketuk aplikasi untuk memasangnya di widget Work Task."
                : dipilih.size() + " ikon di widget. Ketuk ikon untuk melepas, tahan lalu geser untuk mengatur urutan, "
                + "jatuhkan di atas ikon lain untuk membuat grup (paling banyak " + WidgetTugas.Pintasan.MAKS_GRUP
                + " aplikasi). Ketuk grup untuk mengubahnya.");
    }

    /** Posisi baris di daftar sebagai indeks di dipilih, atau -1 bila bukan sel "Di widget". */
    private int indeksDipilih(int posisi) {
        if (posisi < 0 || posisi >= isi.size() || !(isi.get(posisi) instanceof WidgetTugas.Pintasan)) return -1;
        return dipilih.indexOf(isi.get(posisi));
    }

    private String namaAplikasi(String paket) {
        Aplikasi a = semua.get(paket);
        return a == null ? paket : a.nama;
    }

    private Drawable ikonGrup(WidgetTugas.Pintasan g) {
        List<Drawable> d = new ArrayList<>();
        for (String p : g.isi) d.add(ikonDari(p));
        return new BitmapDrawable(getResources(), WidgetTugas.gambarGrup(d));
    }

    /** Ikon a dijatuhkan di atas ikon b. Grup tidak bisa masuk ke grup lain, dan grup yang sudah berisi 9 aplikasi penuh. */
    private boolean bolehGabung(int a, int b) {
        if (a < 0 || b < 0 || a == b) return false;
        WidgetTugas.Pintasan x = dipilih.get(a), y = dipilih.get(b);
        return !(x.grup() && y.grup()) && !x.penuh() && !y.penuh();
    }

    private void gabung(WidgetTugas.Pintasan x, WidgetTugas.Pintasan y) {
        if (!dipilih.contains(x) || !dipilih.contains(y)) return;
        if (y.grup()) {   // aplikasi masuk ke grup
            y.isi.add(x.paket);
            dipilih.remove(x);
        } else if (x.grup()) {   // grup dijatuhkan di atas aplikasi: aplikasi itu masuk, grup pindah ke tempatnya
            x.isi.add(0, y.paket);
            dipilih.remove(x);
            dipilih.set(dipilih.indexOf(y), x);
        } else {   // dua aplikasi: grup baru di tempat aplikasi tujuan
            mintaNama("Grup baru", "", "Buat", nama -> {
                if (!dipilih.contains(x) || !dipilih.contains(y)) return;
                List<String> anggota = new ArrayList<>();
                anggota.add(y.paket);
                anggota.add(x.paket);
                dipilih.set(dipilih.indexOf(y), WidgetTugas.Pintasan.grupBaru(nama, anggota));
                dipilih.remove(x);
                simpan();
                susun();
                tulisHitung();
            });
            return;
        }
        simpan();
        susun();
        tulisHitung();
    }

    private interface Terima { void nama(String n); }

    private EditText kolomNama(String awal) {
        EditText e = new EditText(this);
        e.setText(awal);
        e.setHint(R.string.nama_grup);
        e.setSingleLine(true);
        e.setInputType(android.text.InputType.TYPE_CLASS_TEXT | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        e.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(40)});
        e.setSelection(e.length());
        return e;
    }

    private void mintaNama(String judul, String awal, String tombol, Terima t) {
        EditText e = kolomNama(awal);
        LinearLayout bungkus = bungkus(e);
        AlertDialog d = new AlertDialog.Builder(this).setTitle(judul).setView(bungkus)
                .setPositiveButton(tombol, (x, y) -> {
                    String n = e.getText().toString().trim();
                    t.nama(n.isEmpty() ? "Grup" : n);
                })
                .setNegativeButton("Batal", null).create();
        d.getWindow().setSoftInputMode(android.view.WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE);
        d.show();
        e.requestFocus();
    }

    private LinearLayout bungkus(View... anak) {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        int p = Math.round(20 * getResources().getDisplayMetrics().density);
        l.setPadding(p, p / 2, p, 0);
        for (View v : anak) l.addView(v);
        return l;
    }

    /** Ketuk grup: ubah nama, keluarkan aplikasi (hapus centangnya), atau bubarkan grup. */
    private void aturGrup(WidgetTugas.Pintasan g) {
        EditText e = kolomNama(g.nama);
        LinearLayout l = bungkus(e);
        TextView ket = new TextView(this);
        ket.setText("Hapus centang untuk mengeluarkan aplikasi dari grup.");
        ket.setTextSize(13);
        ket.setTextColor(0xFF667085);
        ket.setPadding(0, Math.round(10 * getResources().getDisplayMetrics().density), 0, 0);
        l.addView(ket);
        Set<String> keluar = new HashSet<>();
        for (String p : g.isi) {
            View b = getLayoutInflater().inflate(R.layout.pintasan_baris, l, false);
            b.setBackgroundColor(0);
            ((ImageView) b.findViewById(R.id.pintasan_ikon)).setImageDrawable(ikonDari(p));
            ((TextView) b.findViewById(R.id.pintasan_nama)).setText(namaAplikasi(p));
            ImageView centang = b.findViewById(R.id.pintasan_centang);
            centang.setImageResource(R.drawable.tugas_selesai);
            b.findViewById(R.id.pintasan_geser).setVisibility(View.GONE);
            b.setOnClickListener(x -> {
                boolean lepas = keluar.add(p) || !keluar.remove(p);
                centang.setImageResource(lepas ? R.drawable.tugas_belum : R.drawable.tugas_selesai);
            });
            l.addView(b);
        }
        android.widget.ScrollView gulir = new android.widget.ScrollView(this);
        gulir.addView(l);
        new AlertDialog.Builder(this).setTitle("Grup").setView(gulir)
                .setPositiveButton("Simpan", (x, y) -> {
                    String n = e.getText().toString().trim();
                    if (!n.isEmpty()) g.nama = n;
                    int i = dipilih.indexOf(g);
                    if (i < 0) return;
                    List<String> lepas = new ArrayList<>();
                    for (String p : g.isi) if (keluar.contains(p)) lepas.add(p);
                    g.isi.removeAll(lepas);
                    for (int k = 0; k < lepas.size(); k++) dipilih.add(i + 1 + k, new WidgetTugas.Pintasan(lepas.get(k)));   // keluar ke sebelah grup
                    rapikan();
                    simpan();
                    susun();
                    tulisHitung();
                })
                .setNeutralButton("Bubarkan", (x, y) -> {
                    int i = dipilih.indexOf(g);
                    if (i < 0) return;
                    dipilih.remove(i);
                    for (int k = 0; k < g.isi.size(); k++) dipilih.add(i + k, new WidgetTugas.Pintasan(g.isi.get(k)));
                    simpan();
                    susun();
                    tulisHitung();
                })
                .setNegativeButton("Batal", null).show();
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
                if (i != RecyclerView.NO_POSITION) pilih(isi.get(i));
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
            View v = h.itemView;
            if (o instanceof WidgetTugas.Pintasan) {
                WidgetTugas.Pintasan p = (WidgetTugas.Pintasan) o;
                v.setBackgroundResource(R.color.meja);
                String nama = p.grup() ? p.nama : namaAplikasi(p.paket);
                ((ImageView) v.findViewById(R.id.pintasan_ikon)).setImageDrawable(p.grup() ? ikonGrup(p) : ikonDari(p.paket));
                ((TextView) v.findViewById(R.id.pintasan_nama)).setText(nama);
                v.setContentDescription(p.grup()
                        ? "Grup " + nama + ", " + p.isi.size() + " aplikasi. Ketuk untuk mengubah, tahan lalu geser untuk memindah."
                        : "Di widget: " + nama + ". Ketuk untuk melepas, tahan lalu geser untuk memindah atau menumpuk jadi grup.");
                return;
            }
            Aplikasi a = (Aplikasi) o;
            ((ImageView) v.findViewById(R.id.pintasan_ikon)).setImageDrawable(ikonDari(a.paket));
            ((TextView) v.findViewById(R.id.pintasan_nama)).setText(a.nama);
            ((ImageView) v.findViewById(R.id.pintasan_centang)).setImageResource(R.drawable.tugas_belum);
            v.findViewById(R.id.pintasan_geser).setVisibility(View.GONE);
            v.setContentDescription("Belum di widget: " + a.nama);
        }
    }

    /**
     * Tahan lalu geser hanya di bagian "Di widget", ke segala arah seperti di widget; urutan tersimpan saat dilepas.
     * Bila titik tengah ikon yang diseret berada di tengah ikon lain, ikon itu ditandai dan melepas di sana = jadi grup.
     */
    private class Seret extends ItemTouchHelper.Callback {
        private boolean berubah;
        private RecyclerView.ViewHolder tujuan;   // ikon yang akan ditumpuk, bila dilepas sekarang

        private void tandai(RecyclerView.ViewHolder t, boolean ya) {
            if (t == null) return;
            t.itemView.setBackgroundResource(ya ? R.drawable.pintasan_gabung : R.color.meja);
            t.itemView.animate().scaleX(ya ? 1.1f : 1f).scaleY(ya ? 1.1f : 1f).setDuration(120).start();
        }

        @Override
        public void onChildDraw(@NonNull Canvas c, @NonNull RecyclerView r, @NonNull RecyclerView.ViewHolder h, float dX, float dY, int keadaan, boolean aktif) {
            super.onChildDraw(c, r, h, dX, dY, keadaan, aktif);
            if (keadaan != ItemTouchHelper.ACTION_STATE_DRAG || !aktif) return;
            View v = h.itemView;
            float cx = v.getLeft() + dX + v.getWidth() / 2f, cy = v.getTop() + dY + v.getHeight() / 2f;
            int a = indeksDipilih(h.getBindingAdapterPosition());
            RecyclerView.ViewHolder baru = null;
            for (int i = 0; i < r.getChildCount(); i++) {
                View w = r.getChildAt(i);
                if (w == v) continue;
                RecyclerView.ViewHolder t = r.getChildViewHolder(w);
                if (!bolehGabung(a, indeksDipilih(t.getBindingAdapterPosition()))) continue;
                if (Math.abs(cx - (w.getX() + w.getWidth() / 2f)) < w.getWidth() * .28f
                        && Math.abs(cy - (w.getY() + w.getHeight() / 2f)) < w.getHeight() * .28f) {
                    baru = t;
                    break;
                }
            }
            if (baru != tujuan) {
                tandai(tujuan, false);
                tujuan = baru;
                tandai(tujuan, true);
            }
        }

        @Override
        public RecyclerView.ViewHolder chooseDropTarget(@NonNull RecyclerView.ViewHolder h, @NonNull List<RecyclerView.ViewHolder> calon, int x, int y) {
            return tujuan != null ? null : super.chooseDropTarget(h, calon, x, y);   // sedang di atas ikon lain: tumpuk, jangan geser urutan
        }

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
            if (tujuan != null) {
                RecyclerView.ViewHolder t = tujuan;
                tujuan = null;
                tandai(t, false);
                int a = indeksDipilih(h.getBindingAdapterPosition()), b = indeksDipilih(t.getBindingAdapterPosition());
                if (bolehGabung(a, b)) {
                    WidgetTugas.Pintasan x = dipilih.get(a), y = dipilih.get(b);
                    r.post(() -> gabung(x, y));
                }
            }
        }
    }
}
