package id.bukukerja.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInstaller;

/** Menerima hasil pemasangan update dari Android. Tidak diekspor: aplikasi lain tidak bisa memanggilnya. */
public class HasilPasang extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        int status = intent.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE);
        MainActivity layar = MainActivity.aktif;
        if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
            Intent tanya = intent.getParcelableExtra(Intent.EXTRA_INTENT);
            if (tanya == null) return;
            if (layar != null) layar.startActivity(tanya);
            else context.startActivity(tanya.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } else if (status != PackageInstaller.STATUS_SUCCESS && layar != null) {
            layar.kirim(status == PackageInstaller.STATUS_FAILURE_ABORTED ? "batal" : "gagal",
                    "pesan", "Android menolak pemasangan (kode " + status + ").");
        }
    }
}
