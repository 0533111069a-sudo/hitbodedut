package app.hitbodedut;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.VibrationEffect;
import android.os.Vibrator;
import android.webkit.JavascriptInterface;

/** הגשר בין הדף (window.Android) לטלפון. כל קריאה מגיעה מתוך הדף של האפליקציה בלבד. */
public class Bridge {
    static final String PREFS = "hitb";
    private final MainActivity act;

    Bridge(MainActivity act) {
        this.act = act;
    }

    static SharedPreferences prefs(Context c) {
        return c.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    @JavascriptInterface
    @SuppressWarnings("deprecation")
    public void vibrate(long ms) {
        Vibrator v = (Vibrator) act.getSystemService(Context.VIBRATOR_SERVICE);
        if (v == null || !v.hasVibrator()) return;
        long d = Math.max(20, Math.min(ms, 1500));
        if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createOneShot(d, VibrationEffect.DEFAULT_AMPLITUDE));
        else v.vibrate(d);
    }

    @JavascriptInterface
    public void keepScreenOn(boolean on) {
        act.keepScreenOn(on);
    }

    @JavascriptInterface
    public void setTheme(String bg, boolean dark) {
        act.applyTheme(bg, dark);
    }

    @JavascriptInterface
    public void requestNotifications() {
        act.requestNotifications();
    }

    /** תזכורת עדינה: שעה בפורמט HH:MM, ימים כמספרים 0=ראשון..6=שבת מופרדים בפסיק (ריק = כל יום). */
    @JavascriptInterface
    public void setReminder(boolean enabled, String time, String days, String title, String body) {
        prefs(act).edit()
                .putBoolean("rem_on", enabled)
                .putString("rem_time", time == null ? "07:30" : time)
                .putString("rem_days", days == null ? "" : days)
                .putString("rem_title", title == null ? "" : title)
                .putString("rem_body", body == null ? "" : body)
                .apply();
        Reminders.schedule(act);
    }

    /** הווידג׳ט: רשימת משפטים (JSON של {t,s}) וכותרת. מתחלף משפט בכל יום. */
    @JavascriptInterface
    public void setWidget(String json, String title) {
        prefs(act).edit()
                .putString("wid_list", json == null ? "[]" : json)
                .putString("wid_title", title == null ? "" : title)
                .apply();
        WidgetProvider.updateAll(act);
    }
}
