package app.hitbodedut;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;

import java.util.Calendar;
import java.util.HashSet;
import java.util.Set;

/** תזמון התזכורת הבאה. תזכורת "עדינה": ייתכן איחור של כמה דקות כשהטלפון במצב חיסכון. */
final class Reminders {
    private Reminders() { }

    static PendingIntent intent(Context c) {
        Intent i = new Intent(c, ReminderReceiver.class);
        return PendingIntent.getBroadcast(c, 1, i,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
    }

    static void schedule(Context c) {
        AlarmManager am = (AlarmManager) c.getSystemService(Context.ALARM_SERVICE);
        if (am == null) return;
        PendingIntent pi = intent(c);
        am.cancel(pi);
        SharedPreferences p = Bridge.prefs(c);
        if (!p.getBoolean("rem_on", false)) return;
        long at = next(p.getString("rem_time", "07:30"), p.getString("rem_days", ""), System.currentTimeMillis());
        if (at > 0) am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi);
    }

    /** הזמן הבא (במילישניות) שמתאים לשעה ולימים שנבחרו. */
    static long next(String time, String days, long now) {
        int h = 7, m = 30;
        try {
            String[] t = time.split(":");
            h = Integer.parseInt(t[0].trim());
            m = Integer.parseInt(t[1].trim());
        } catch (Exception ignored) { }
        Set<Integer> want = new HashSet<>();
        if (days != null) {
            for (String d : days.split(",")) {
                try {
                    int v = Integer.parseInt(d.trim());
                    if (v >= 0 && v <= 6) want.add(v + 1); // Calendar.SUNDAY == 1
                } catch (Exception ignored) { }
            }
        }
        Calendar cal = Calendar.getInstance();
        cal.setTimeInMillis(now);
        cal.set(Calendar.HOUR_OF_DAY, h);
        cal.set(Calendar.MINUTE, m);
        cal.set(Calendar.SECOND, 0);
        cal.set(Calendar.MILLISECOND, 0);
        for (int i = 0; i < 8; i++) {
            if (cal.getTimeInMillis() > now + 30_000L
                    && (want.isEmpty() || want.contains(cal.get(Calendar.DAY_OF_WEEK)))) {
                return cal.getTimeInMillis();
            }
            cal.add(Calendar.DAY_OF_MONTH, 1);
        }
        return -1;
    }
}
