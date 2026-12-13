# ההתבודדות שלי

אפליקציה אישית ופרטית להתבודדות: טיימר עם עיגול נושם, לוח הלב, תיבת מתנות, גינת רגעים ובנק עידוד. כל משתמש נרשם עם מייל וסיסמה ורואה רק את התוכן שלו.

## מבנה המאגר

| מה | איפה |
|---|---|
| האפליקציה עצמה (קוד המקור, קובץ אחד) | `src/app.html` |
| פרטי החיבור, שם החבילה והגרסה | `config.json` |
| בניית הקובץ הסופי | `python3 tools/build.py` → `web/index.html` |
| גרסת האינטרנט (לאייפון) | `web/` |
| מעטפת אנדרואיד (Java, בלי ספריות חיצוניות) | `android/` |
| מסד הנתונים | `supabase_schema.sql` |
| בנייה אוטומטית | `.github/workflows/` |

## הגדרה ראשונה (פעם אחת)

### 1. Supabase
1. פותחים פרויקט חדש ב-supabase.com.
2. **SQL Editor:** מדביקים את כל `supabase_schema.sql` ולוחצים Run.
3. **Authentication → Sign In / Providers → Email:** מפעילים את Email ואת Confirm email.
4. **Authentication → Emails → Templates:** מחליפים שתי תבניות, כדי שבמייל יגיע קוד (קישור לא יודע לחזור לתוך אפליקציה מותקנת):
   - **Confirm signup**, נושא: `הקוד שלך ל״ההתבודדות שלי״`
     ```html
     <div dir="rtl" style="font-family:sans-serif">
       <h2>ברוכים הבאים לפינה השקטה שלך</h2>
       <p>זה הקוד לאישור החשבון:</p>
       <p style="font-size:28px;letter-spacing:6px"><b>{{ .Token }}</b></p>
       <p>מקלידים אותו באפליקציה. אם לא נרשמת, אפשר להתעלם מהמייל.</p>
     </div>
     ```
   - **Reset password**, נושא: `קוד לאיפוס הסיסמה`
     ```html
     <div dir="rtl" style="font-family:sans-serif">
       <h2>איפוס סיסמה</h2>
       <p>זה הקוד לבחירת סיסמה חדשה:</p>
       <p style="font-size:28px;letter-spacing:6px"><b>{{ .Token }}</b></p>
       <p>אם לא ביקשת איפוס, אפשר להתעלם מהמייל.</p>
     </div>
     ```
5. **Settings → API Keys:** מעתיקים את Project URL ואת המפתח `anon` / `publishable` אל `config.json`.
   **לא** את `service_role` / `secret`: הוא סודי, ו-`tools/build.py` יסרב לבנות איתו.

> שליחת מיילים: השרת המובנה של Supabase מוגבל למספר קטן של מיילים בשעה. כשיש יותר משתמשים, מחברים שירות מיילים (למשל Resend) ב-Authentication → Emails → SMTP Settings.

### 2. GitHub
1. מעלים את כל התיקייה הזאת למאגר הפרטי.
2. **Settings → Secrets and variables → Actions:** מוסיפים את 4 הסודות מהקובץ `GitHub-secrets-hitbodedut.txt`. הקובץ הזה נשלח בנפרד ולא נמצא במאגר.
3. כל `push` ל-`main` בונה אוטומטית קובץ APK להתקנה וקובץ AAB ל-Google Play. הקבצים מתפרסמים ב-**Releases** של המאגר.

### 3. אייפון (גרסת אינטרנט שמוסיפים למסך הבית)
התיקייה `web/` היא אתר מוכן, שאפשר לפרסם באחת משתי דרכים:
- **GitHub Pages:** Settings → Pages → Source: GitHub Actions. במאגר פרטי זה דורש תוכנית בתשלום.
- **Netlify או Cloudflare Pages:** בחינם. מחברים את המאגר, פקודת בנייה `python3 tools/build.py`, ותיקיית פרסום `web`.

אחרי הפרסום, באייפון: פותחים את הכתובת ב-Safari, לוחצים שיתוף ובוחרים "הוספה למסך הבית".

## עדכון גרסה
1. משנים את `src/app.html`.
2. ב-`config.json` מעלים את `versionCode` באחד, ואם רוצים גם את `versionName`.
3. עושים push. ה-APK החדש מותקן מעל הקודם, והתוכן נשאר, כי הוא שמור ב-Supabase.

## פרטיות
- כל טבלה מוגנת ב-RLS: כל משתמש רואה, יוצר, עורך ומוחק רק שורות שה-`user_id` שלהן הוא שלו.
- סיסמאות נשמרות מוצפנות ב-Supabase. אף אחד לא רואה אותן.
- בעלת הפרויקט יכולה טכנית לצפות במסד הנתונים דרך לוח הבקרה של Supabase.
- כל משתמש יכול למחוק את החשבון שלו ואת כל התוכן מתוך ההגדרות (`delete_my_account`).
- האפליקציה לא שומרת תוכן אישי בטלפון. נשמרים רק פרטי ההתחברות, ובשביל הווידג׳ט והתזכורת: משפטי החיזוק וההגדרות שלהם.
