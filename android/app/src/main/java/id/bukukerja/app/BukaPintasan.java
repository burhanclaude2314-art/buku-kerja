package id.bukukerja.app;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

/**
 * Ikon di widget diketuk: buka aplikasinya, atau buka Pintasan app untuk tombol +.
 * Lewat sini karena widget hanya bisa mengisi extra ke template, tidak bisa mengganti aplikasi tujuan.
 */
public class BukaPintasan extends Activity {
    @Override
    protected void onCreate(Bundle simpanan) {
        super.onCreate(simpanan);
        String paket = getIntent().getStringExtra("paket");
        if (paket == null) {
            startActivity(new Intent(this, PintasanApp.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
        } else {
            Intent buka = getPackageManager().getLaunchIntentForPackage(paket);
            if (buka != null) startActivity(buka.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            else Toast.makeText(this, "Aplikasi ini sudah tidak terpasang.", Toast.LENGTH_SHORT).show();
        }
        finish();
    }
}
