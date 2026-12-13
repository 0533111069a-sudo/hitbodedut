package app.hitbodedut;

import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.appwidget.AppWidgetProvider;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.view.View;
import android.widget.RemoteViews;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Calendar;

/** ווידג׳ט למסך הבית: משפט חיזוק אחד מתוך המשפטים שסומנו "כרטיסיית חיזוק יומית". מתחלף כל יום. */
public class WidgetProvider extends AppWidgetProvider {

    @Override
    public void onUpdate(Context c, AppWidgetManager mgr, int[] ids) {
        for (int id : ids) mgr.updateAppWidget(id, views(c));
    }

    static void updateAll(Context c) {
        AppWidgetManager mgr = AppWidgetManager.getInstance(c);
        int[] ids = mgr.getAppWidgetIds(new ComponentName(c, WidgetProvider.class));
        if (ids == null || ids.length == 0) return;
        RemoteViews v = views(c);
        for (int id : ids) mgr.updateAppWidget(id, v);
    }

    static RemoteViews views(Context c) {
        SharedPreferences p = Bridge.prefs(c);
        RemoteViews v = new RemoteViews(c.getPackageName(), R.layout.widget);
        String title = p.getString("wid_title", "");
        v.setTextViewText(R.id.w_title, title.isEmpty() ? c.getString(R.string.widget_label) : title);

        String text = c.getString(R.string.widget_empty), src = "";
        try {
            JSONArray a = new JSONArray(p.getString("wid_list", "[]"));
            if (a.length() > 0) {
                Calendar cal = Calendar.getInstance();
                int day = cal.get(Calendar.YEAR) * 400 + cal.get(Calendar.DAY_OF_YEAR);
                JSONObject o = a.getJSONObject(day % a.length());
                text = o.optString("t", text);
                src = o.optString("s", "");
            }
        } catch (Exception ignored) { }
        v.setTextViewText(R.id.w_text, text);
        v.setTextViewText(R.id.w_src, src);
        v.setViewVisibility(R.id.w_src, src.isEmpty() ? View.GONE : View.VISIBLE);

        Intent open = new Intent(c, MainActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(c, 3, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        v.setOnClickPendingIntent(R.id.w_root, pi);
        return v;
    }
}
