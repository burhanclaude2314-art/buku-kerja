package id.bukukerja.app;

import android.app.Activity;
import android.appwidget.AppWidgetManager;
import android.content.Intent;
import android.os.Bundle;
import android.widget.SeekBar;
import android.widget.TextView;

/**
 * Setelan widget Work Task: transparansi latar. Muncul saat widget ditahan lalu dipilih Setelan widget
 * (Android 12 ke atas), atau saat widget dipasang di Android lama. Geseran langsung terlihat di widget.
 */
public class AturWidget extends Activity {
    @Override
    protected void onCreate(Bundle simpanan) {
        super.onCreate(simpanan);
        int id = getIntent().getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID);
        // langsung OK: widget yang baru dipasang tidak boleh hilang hanya karena setelan ini ditutup
        setResult(RESULT_OK, new Intent().putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id));
        setContentView(R.layout.atur_widget);

        TextView angka = findViewById(R.id.atur_angka);
        SeekBar geser = findViewById(R.id.atur_geser);
        int awal = WidgetTugas.transparan(getApplicationContext());
        geser.setProgress(awal / 5);
        angka.setText(awal + "%");
        geser.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override public void onProgressChanged(SeekBar s, int nilai, boolean pengguna) {
                angka.setText(nilai * 5 + "%");
                if (pengguna) WidgetTugas.simpanTransparan(getApplicationContext(), nilai * 5);
            }
            @Override public void onStartTrackingTouch(SeekBar s) { }
            @Override public void onStopTrackingTouch(SeekBar s) { }
        });
        findViewById(R.id.atur_selesai).setOnClickListener(v -> finish());
    }
}
