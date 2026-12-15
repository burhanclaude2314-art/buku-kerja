package id.bukukerja.app;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.graphics.Paint;
import android.os.Build;
import android.util.Log;
import android.widget.RemoteViews;
import android.widget.RemoteViewsService;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

/**
 * Widget Work Task di layar utama. Daftar aslinya ada di localStorage halaman; setiap berubah, halaman mengirim salinannya
 * ke sini lewat Android.simpanTugas. Widget hanya menampilkan: ketukan membuka aplikasi.
 */
public class WidgetTugas extends AppWidgetProvider {
    private static final String SIMPANAN = "widget", KUNCI = "tugas";

    /** Salinan baru dari halaman: [{id, teks, selesai}]. */
    static void simpan(Context c, String json) {
        if (json.equals(baca(c))) return;
        c.getSharedPreferences(SIMPANAN, Context.MODE_PRIVATE).edit().putString(KUNCI, json).commit();
        AppWidgetManager m = AppWidgetManager.getInstance(c);
        int[] id = m.getAppWidgetIds(new ComponentName(c, WidgetTugas.class));
        if (id.length > 0) perbarui(c, m, id);
    }

    private static String baca(Context c) {
        return c.getSharedPreferences(SIMPANAN, Context.MODE_PRIVATE).getString(KUNCI, null);
    }

    private static JSONArray daftar(Context c) {
        try {
            String s = baca(c);
            return s == null ? new JSONArray() : new JSONArray(s);
        } catch (JSONException e) {
            Log.e("BukuKerja", "Daftar widget tidak terbaca", e);
            return new JSONArray();
        }
    }

    private static boolean selesai(JSONArray d, int i) {
        JSONObject t = d.optJSONObject(i);
        return t != null && t.optBoolean("selesai");
    }

    @Override
    public void onUpdate(Context c, AppWidgetManager m, int[] id) {
        perbarui(c, m, id);
    }

    private static void perbarui(Context c, AppWidgetManager m, int[] id) {
        JSONArray d = daftar(c);
        int n = 0;
        for (int i = 0; i < d.length(); i++) if (selesai(d, i)) n++;

        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_tugas);
        v.setTextViewText(R.id.widget_hitung, d.length() == 0 ? "" : n + " dari " + d.length() + " selesai");
        v.setTextViewText(R.id.widget_kosong, baca(c) == null ? "Ketuk untuk memuat task" : "Belum ada task");
        v.setRemoteAdapter(R.id.widget_daftar, new Intent(c, Baris.class));
        v.setEmptyView(R.id.widget_daftar, R.id.widget_kosong);

        Intent buka = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        Intent tugas = new Intent(buka).putExtra("tugas", true);
        int bendera = PendingIntent.FLAG_UPDATE_CURRENT;
        v.setOnClickPendingIntent(R.id.widget_logo, PendingIntent.getActivity(c, 10, buka, bendera | PendingIntent.FLAG_IMMUTABLE));
        v.setOnClickPendingIntent(R.id.widget_akar, PendingIntent.getActivity(c, 11, tugas, bendera | PendingIntent.FLAG_IMMUTABLE));
        // Baris daftar hanya bisa diketuk lewat template, dan template harus bisa diubah sistem
        v.setPendingIntentTemplate(R.id.widget_daftar, PendingIntent.getActivity(c, 12, tugas,
                bendera | (Build.VERSION.SDK_INT >= 31 ? PendingIntent.FLAG_MUTABLE : 0)));
        m.updateAppWidget(id, v);
        m.notifyAppWidgetViewDataChanged(id, R.id.widget_daftar);
    }

    /** Baris-baris task untuk ListView di widget. */
    public static class Baris extends RemoteViewsService {
        @Override
        public RemoteViewsFactory onGetViewFactory(Intent i) {
            Context c = getApplicationContext();
            return new RemoteViewsFactory() {
                private JSONArray d = new JSONArray();

                @Override public void onCreate() { }
                @Override public void onDataSetChanged() { d = daftar(c); }
                @Override public void onDestroy() { }
                @Override public int getCount() { return d.length(); }
                @Override public RemoteViews getLoadingView() { return null; }
                @Override public int getViewTypeCount() { return 1; }
                @Override public long getItemId(int i) { return i; }
                @Override public boolean hasStableIds() { return false; }

                @Override
                public RemoteViews getViewAt(int i) {
                    RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget_tugas_baris);
                    JSONObject t = d.optJSONObject(i);
                    boolean beres = selesai(d, i);
                    v.setTextViewText(R.id.widget_teks, t == null ? "" : t.optString("teks"));
                    v.setTextColor(R.id.widget_teks, beres ? 0xFF667085 : 0xFF1F2D47);
                    v.setInt(R.id.widget_teks, "setPaintFlags", Paint.ANTI_ALIAS_FLAG | (beres ? Paint.STRIKE_THRU_TEXT_FLAG : 0));
                    v.setImageViewResource(R.id.widget_centang, beres ? R.drawable.tugas_selesai : R.drawable.tugas_belum);
                    v.setContentDescription(R.id.widget_baris, (beres ? "Selesai: " : "Belum: ") + (t == null ? "" : t.optString("teks")));
                    v.setOnClickFillInIntent(R.id.widget_baris, new Intent());
                    return v;
                }
            };
        }
    }
}
