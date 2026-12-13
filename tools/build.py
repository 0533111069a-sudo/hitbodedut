#!/usr/bin/env python3
"""בונה את web/index.html מתוך src/app.html: מכניס את ספריית Supabase ואת פרטי החיבור מ-config.json.
הרצה: python3 tools/build.py"""
import json, pathlib, sys
root = pathlib.Path(__file__).resolve().parent.parent
cfg = json.loads((root / 'config.json').read_text(encoding='utf-8'))
src = (root / 'src' / 'app.html').read_text(encoding='utf-8')
lib = next((root / 'vendor').glob('supabase-*.js')).read_text(encoding='utf-8')
url, key = cfg.get('supabaseUrl', '').strip(), cfg.get('supabaseAnonKey', '').strip()
if key.startswith('sb_secret_') or key.count('.') == 2 and '"role":"service_role"' in __import__('base64').urlsafe_b64decode(key.split('.')[1] + '==').decode('utf-8', 'ignore').replace(' ', ''):
    sys.exit('שגיאה: זה מפתח service_role. צריך את המפתח anon public בלבד.')
conf = json.dumps({'url': url, 'anonKey': key, 'siteUrl': cfg.get('webUrl', '')}, ensure_ascii=False)
links = ('<link rel="manifest" href="manifest.webmanifest">\n'
         '<link rel="icon" type="image/png" sizes="192x192" href="icons/icon-192.png">\n'
         '<link rel="apple-touch-icon" href="icons/apple-touch-icon.png">')
out = src.replace('<!--PWA_LINKS-->', links)
out = out.replace('<!--SUPABASE_LIB-->', '<script>\n' + lib.replace('</script', '<\\/script') + '\n</script>')
out = out.replace("window.HITB_CONFIG = window.HITB_CONFIG || { url: '', anonKey: '' };", f'window.HITB_CONFIG = {conf};')
assert 'window.HITB_CONFIG = {' in out
(root / 'web' / 'index.html').write_text(out, encoding='utf-8')
print(f"web/index.html: {len(out)//1024} KB, {'מחובר ל-Supabase' if url and key else 'מצב תצוגה מקדימה (אין פרטי חיבור)'}")
