package app.hitbodedut;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** אחרי הפעלה מחדש של הטלפון, עדכון אפליקציה או שינוי שעה: מתזמן שוב את התזכורת ומרענן את הווידג׳ט. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context c, Intent intent) {
        Reminders.schedule(c);
        WidgetProvider.updateAll(c);
    }
}
