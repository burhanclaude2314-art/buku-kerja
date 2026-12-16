package id.bukukerja.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.util.Log;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

import java.util.Map;

/**
 * Laporan baru dari alat/kirim-laporan.mjs: pop-up di atas aplikasi lain bila diizinkan, dan selalu ada notifikasinya.
 * Pesannya hanya berisi "data", karena pesan berisi "notification" ditampilkan Android sendiri tanpa lewat sini.
 */
public class PesanMasuk extends FirebaseMessagingService {
    private static final String SALURAN = "pesan", SALURAN_POPUP = "pesan-popup";

    static void siapkanSaluran(Context c) {
        NotificationManager nm = c.getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel(SALURAN, "Pesan masuk", NotificationManager.IMPORTANCE_HIGH));
        // Tetap berbunyi, tetapi tidak turun dari atas layar karena pop-upnya sudah ada
        nm.createNotificationChannel(new NotificationChannel(SALURAN_POPUP, "Pesan masuk dengan pop-up", NotificationManager.IMPORTANCE_DEFAULT));
    }

    static Intent bukaPesan(Context c, String id) {
        return new Intent(c, MainActivity.class).putExtra("pesan", id)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
    }

    @Override
    public void onMessageReceived(RemoteMessage pesan) {
        MainActivity layar = MainActivity.aktif;
        if (layar != null) layar.adaPesan();
        Map<String, String> d = pesan.getData();
        String id = d.get("pesan"), judul = d.get("judul");
        if (id == null || judul == null) return;
        if (layar == null) WidgetTugas.tambahPesan(getApplicationContext());   // lencana amplop di widget
        String isi = d.getOrDefault("isi", ""), pengirim = d.getOrDefault("pengirim", "");
        boolean popup = Settings.canDrawOverlays(this);

        siapkanSaluran(this);
        Notification n = new Notification.Builder(this, popup ? SALURAN_POPUP : SALURAN)
                .setSmallIcon(R.drawable.ikon_pesan).setColor(getColor(R.color.meja))
                .setContentTitle(judul).setContentText(isi).setStyle(new Notification.BigTextStyle().bigText(isi))
                .setContentIntent(PendingIntent.getActivity(this, id.hashCode(), bukaPesan(this, id),
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT))
                .setAutoCancel(true).build();
        getSystemService(NotificationManager.class).notify(id, 0, n);

        if (popup) new Handler(Looper.getMainLooper()).post(() -> {
            try {
                PopupPesan.tampilkan(getApplicationContext(), id, judul, isi, pengirim);
            } catch (RuntimeException e) {
                Log.e("BukuKerja", "Pop-up tidak bisa tampil", e);   // notifikasinya tetap ada
            }
        });
    }
}
