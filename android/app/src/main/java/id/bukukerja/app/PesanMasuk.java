package id.bukukerja.app;

import com.google.firebase.messaging.FirebaseMessagingService;
import com.google.firebase.messaging.RemoteMessage;

/** Saat aplikasi sedang dilihat, pesan baru langsung masuk ke daftarnya. Selain itu Android sendiri yang menampilkan notifikasi. */
public class PesanMasuk extends FirebaseMessagingService {
    @Override
    public void onMessageReceived(RemoteMessage pesan) {
        MainActivity layar = MainActivity.aktif;
        if (layar != null) layar.adaPesan(null);
    }
}
