package id.bukukerja.app;

import android.app.NotificationManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.PixelFormat;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Kertas laporan yang muncul di tengah layar, di atas aplikasi apa pun. Hanya dipakai dari thread utama. */
final class PopupPesan {
    private static final int KERTAS = 0xFFF8F1E0, TINTA = 0xFF1F2A44, PUDAR = 0xFF6B6F7B;
    private static View tampil;
    private static int jumlah;

    private PopupPesan() { }

    /** Laporan berikutnya menggantikan yang belum ditutup; jumlahnya ditulis di atas. */
    static void tampilkan(Context c, String id, String judul, String isi, String pengirim) {
        WindowManager wm = c.getSystemService(WindowManager.class);
        int belum = tampil == null ? 1 : jumlah + 1;
        tutup(wm);

        LinearLayout kertas = new LinearLayout(c);
        kertas.setOrientation(LinearLayout.VERTICAL);
        kertas.setPadding(dp(c, 20), dp(c, 18), dp(c, 12), dp(c, 8));
        GradientDrawable latar = new GradientDrawable();
        latar.setColor(KERTAS);
        latar.setCornerRadius(dp(c, 8));
        latar.setStroke(dp(c, 2), c.getColor(R.color.meja));
        kertas.setBackground(latar);

        String kepala = belum > 1 ? belum + " laporan baru" : "Laporan baru";
        kertas.addView(teks(c, pengirim.isEmpty() ? kepala : kepala + " \u00b7 " + pengirim, 13, PUDAR, Typeface.DEFAULT, 1));
        kertas.addView(teks(c, judul, 19, TINTA, Typeface.create(Typeface.SERIF, Typeface.BOLD), 3));
        if (!isi.isEmpty()) kertas.addView(teks(c, isi, 15, TINTA, Typeface.SERIF, 8));

        LinearLayout tombol = new LinearLayout(c);
        tombol.setGravity(Gravity.END);
        tombol.addView(tombol(c, "Tutup", v -> tutup(wm)));
        tombol.addView(tombol(c, "Buka", v -> {
            tutup(wm);
            c.getSystemService(NotificationManager.class).cancel(id, 0);
            c.startActivity(PesanMasuk.bukaPesan(c, id));
        }));
        kertas.addView(tombol, new LinearLayout.LayoutParams(-1, -2));

        int lebar = Math.min(c.getResources().getDisplayMetrics().widthPixels - dp(c, 32), dp(c, 420));
        // Tidak mengambil fokus: ketikan di aplikasi lain tidak terputus
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(lebar, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.CENTER;
        p.setTitle("PopupPesan");
        wm.addView(kertas, p);
        tampil = kertas;
        jumlah = belum;
    }

    private static void tutup(WindowManager wm) {
        if (tampil == null) return;
        View v = tampil;
        tampil = null;
        wm.removeView(v);
    }

    private static TextView teks(Context c, String t, int sp, int warna, Typeface huruf, int baris) {
        TextView v = new TextView(c);
        v.setText(t);
        v.setTextSize(sp);
        v.setTextColor(warna);
        v.setTypeface(huruf);
        v.setMaxLines(baris);
        v.setEllipsize(TextUtils.TruncateAt.END);
        v.setPadding(0, 0, dp(c, 8), dp(c, 6));
        return v;
    }

    private static Button tombol(Context c, String t, View.OnClickListener aksi) {
        Button b = new Button(c);
        b.setText(t);
        b.setAllCaps(false);
        b.setTextSize(16);
        b.setTextColor(TINTA);
        b.setBackgroundColor(Color.TRANSPARENT);
        b.setMinHeight(dp(c, 48));
        b.setOnClickListener(aksi);
        return b;
    }

    private static int dp(Context c, int n) {
        return Math.round(n * c.getResources().getDisplayMetrics().density);
    }
}
