-- ============================================================================
--  "ההתבודדות שלי" — סכמת Supabase, גרסה 1
--  להרצה פעם אחת ב-SQL Editor של Supabase, על פרויקט נקי.
--  דורש Postgres 15 ומעלה (ברירת המחדל ב-Supabase).
--
--  עקרונות:
--  • לכל שורה יש user_id שברירת המחדל שלו היא auth.uid(), כך שהקליינט לא צריך לשלוח אותו.
--  • כל הטבלאות תחת RLS: כל משתמש רואה, מוסיף, עורך ומוחק רק את השורות שלו.
--  • מפתחות זרים מורכבים (id, user_id) מונעים קישור של מתנה לתפילה של משתמש אחר.
--  • גם משתמש אורח (Anonymous Sign-in) מקבל auth.uid() אמיתי, ולכן ה-RLS חל גם עליו.
-- ============================================================================


-- ─────────────────────────────────────────────────────────────
-- 0. פונקציית עזר: עדכון אוטומטי של updated_at
-- ─────────────────────────────────────────────────────────────
create or replace function public.set_updated_at()
returns trigger
language plpgsql
set search_path = ''
as $$
begin
  new.updated_at = now();
  return new;
end;
$$;


-- ─────────────────────────────────────────────────────────────
-- 1. user_preferences — המרחב, ערכת הנושא, הקצב והמטרות
-- ─────────────────────────────────────────────────────────────
create table public.user_preferences (
  user_id                   uuid primary key default auth.uid()
                            references auth.users(id) on delete cascade,
  space_name                text not null default 'הפינה השקטה שלי'
                            check (char_length(space_name) between 1 and 60),
  display_name              text check (char_length(display_name) <= 40),
  theme                     text not null default 'morning_field'
                            check (theme in ('morning_field', 'warm_sunset', 'quiet_night')),

  -- היעד האישי (גמיש, ולא נבדק מול שום ציון)
  goal_sessions_per_week    smallint check (goal_sessions_per_week between 1 and 14),
  goal_minutes              smallint check (goal_minutes between 1 and 240),
  goal_note                 text check (char_length(goal_note) <= 140),   -- ניסוח חופשי, למשל "כל בוקר 10 דקות"
  default_duration_minutes  smallint not null default 10
                            check (default_duration_minutes between 0 and 240), -- 0 = מצב "פתוח בלי שעון"

  -- ימים ושעות מועדפים
  preferred_days            smallint[] not null default '{}'
                            check (preferred_days <@ array[0,1,2,3,4,5,6]::smallint[]), -- 0 = ראשון … 6 = שבת
  preferred_time_of_day     text not null default 'any'
                            check (preferred_time_of_day in ('morning', 'noon', 'evening', 'night', 'any')),

  -- תזכורת עדינה
  reminder_enabled          boolean not null default false,
  reminder_time             time,

  -- המוקד לחודש הקרוב
  monthly_focus             text check (char_length(monthly_focus) <= 140),

  -- פרטיות
  quick_blur_enabled        boolean not null default true,

  -- התאמה אישית מלאה: כל משתמש משנה לעצמו את הניסוחים והרשימות
  -- custom_copy:  { "<מפתח ניסוח>": "<הטקסט שלי>" }  — רק מה ששונה; מחרוזת ריקה = להסתיר
  -- custom_lists: { "durations":[5,10,20], "tags":["משפחה",...], "cats":[...],
  --                 "ttypes":[...], "focus":[...], "insp":[...] }  — רשימה שלא קיימת = ברירת המחדל
  custom_copy               jsonb not null default '{}'::jsonb
                            check (jsonb_typeof(custom_copy) = 'object' and pg_column_size(custom_copy) < 65536),
  custom_lists              jsonb not null default '{}'::jsonb
                            check (jsonb_typeof(custom_lists) = 'object' and pg_column_size(custom_lists) < 65536),

  created_at                timestamptz not null default now(),
  updated_at                timestamptz not null default now()
);

create trigger trg_user_preferences_updated
  before update on public.user_preferences
  for each row execute function public.set_updated_at();


-- ─────────────────────────────────────────────────────────────
-- 2. encouragements — בנק העידוד האישי
-- ─────────────────────────────────────────────────────────────
create table public.encouragements (
  id                  uuid primary key default gen_random_uuid(),
  user_id             uuid not null default auth.uid()
                      references auth.users(id) on delete cascade,
  content             text not null check (char_length(content) between 1 and 500),
  source              text check (char_length(source) <= 120),          -- מקור הפסוק או הציטוט, לא חובה
  category            text not null default 'אישי'
                      check (char_length(category) between 1 and 30),   -- מתוך הרשימה האישית custom_lists.cats
  is_active           boolean not null default true,
  is_favorite         boolean not null default false,

  -- איפה המשפט יופיע
  show_on_home        boolean not null default true,
  show_during_timer   boolean not null default true,
  show_as_daily_card  boolean not null default false,

  created_at          timestamptz not null default now(),
  updated_at          timestamptz not null default now()
);

create index idx_encouragements_user_active on public.encouragements (user_id, is_active);

create trigger trg_encouragements_updated
  before update on public.encouragements
  for each row execute function public.set_updated_at();


-- ─────────────────────────────────────────────────────────────
-- 3. prayers — התפילות והבקשות ("לוח הלב")
-- ─────────────────────────────────────────────────────────────
create table public.prayers (
  id           uuid primary key default gen_random_uuid(),
  user_id      uuid not null default auth.uid()
               references auth.users(id) on delete cascade,
  title        text not null check (char_length(title) between 1 and 120),
  details      text check (char_length(details) <= 2000),
  tag          text check (char_length(tag) <= 30),   -- בממשק: משפחה / פרנסה / בריאות / שלווה / צמיחה / הודיה, או תגית חופשית
  is_in_heart  boolean not null default true,         -- "כרגע בלב": מוצג אוטומטית בזמן הטיימר
  status       text not null default 'active'
               check (status in ('active', 'answered', 'released')),  -- released = "שחררתי", בלי מחיקה ובלי אשמה
  answered_at  timestamptz,
  sort_order   integer not null default 0,
  created_at   timestamptz not null default now(),
  updated_at   timestamptz not null default now(),
  unique (id, user_id)                                -- בסיס למפתח הזר המורכב ב-gifts
);

create index idx_prayers_user_status on public.prayers (user_id, status, is_in_heart);

create trigger trg_prayers_updated
  before update on public.prayers
  for each row execute function public.set_updated_at();


-- ─────────────────────────────────────────────────────────────
-- 4. sessions — רגעי ההתבודדות
-- ─────────────────────────────────────────────────────────────
create table public.sessions (
  id               uuid primary key default gen_random_uuid(),
  user_id          uuid not null default auth.uid()
                   references auth.users(id) on delete cascade,
  started_at       timestamptz not null default now(),
  ended_at         timestamptz,
  planned_minutes  smallint check (planned_minutes between 0 and 240),         -- 0 = פתוח, null = רגע מהיר בלי טיימר
  actual_seconds   integer  check (actual_seconds between 0 and 86400),         -- null = רגע מהיר בלי טיימר
  note_type        text check (char_length(note_type) <= 30),                   -- מתוך הרשימה האישית custom_lists.ttypes
  note             text check (char_length(note) <= 280),
  mood             text check (char_length(mood) <= 30),
  created_at       timestamptz not null default now(),
  unique (id, user_id)
);

create index idx_sessions_user_started on public.sessions (user_id, started_at desc);


-- ─────────────────────────────────────────────────────────────
-- 5. gifts — המתנות שקיבלתי
-- ─────────────────────────────────────────────────────────────
create table public.gifts (
  id           uuid primary key default gen_random_uuid(),
  user_id      uuid not null default auth.uid()
               references auth.users(id) on delete cascade,
  title        text not null check (char_length(title) between 1 and 140),
  description  text check (char_length(description) <= 2000),
  category     text check (char_length(category) <= 30),
  received_on  date not null default current_date,  -- עדיף שהקליינט ישלח את התאריך המקומי (השרת עובד ב-UTC)
  prayer_id    uuid,                                -- התפילה שהתגשמה, אם יש
  session_id   uuid,                                -- אם נוצרה מתוך סיכום רגע השקט
  created_at   timestamptz not null default now(),
  updated_at   timestamptz not null default now(),

  foreign key (prayer_id, user_id)
    references public.prayers (id, user_id) on delete set null (prayer_id),
  foreign key (session_id, user_id)
    references public.sessions (id, user_id) on delete set null (session_id)
);

create index idx_gifts_user_received on public.gifts (user_id, received_on desc);
create index idx_gifts_prayer        on public.gifts (prayer_id);
create index idx_gifts_session       on public.gifts (session_id);

create trigger trg_gifts_updated
  before update on public.gifts
  for each row execute function public.set_updated_at();


-- ============================================================================
--  RLS: כל משתמש רואה ונוגע רק במה ששלו
--  (select auth.uid()) בתוך סוגריים משפר ביצועים, כי הערך מחושב פעם אחת לשאילתה.
-- ============================================================================

alter table public.user_preferences enable row level security;
alter table public.encouragements   enable row level security;
alter table public.prayers          enable row level security;
alter table public.sessions         enable row level security;
alter table public.gifts            enable row level security;

-- user_preferences
create policy "prefs_select_own" on public.user_preferences
  for select to authenticated using ((select auth.uid()) = user_id);
create policy "prefs_insert_own" on public.user_preferences
  for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "prefs_update_own" on public.user_preferences
  for update to authenticated using ((select auth.uid()) = user_id)
                              with check ((select auth.uid()) = user_id);
create policy "prefs_delete_own" on public.user_preferences
  for delete to authenticated using ((select auth.uid()) = user_id);

-- encouragements
create policy "enc_select_own" on public.encouragements
  for select to authenticated using ((select auth.uid()) = user_id);
create policy "enc_insert_own" on public.encouragements
  for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "enc_update_own" on public.encouragements
  for update to authenticated using ((select auth.uid()) = user_id)
                              with check ((select auth.uid()) = user_id);
create policy "enc_delete_own" on public.encouragements
  for delete to authenticated using ((select auth.uid()) = user_id);

-- prayers
create policy "prayers_select_own" on public.prayers
  for select to authenticated using ((select auth.uid()) = user_id);
create policy "prayers_insert_own" on public.prayers
  for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "prayers_update_own" on public.prayers
  for update to authenticated using ((select auth.uid()) = user_id)
                              with check ((select auth.uid()) = user_id);
create policy "prayers_delete_own" on public.prayers
  for delete to authenticated using ((select auth.uid()) = user_id);

-- sessions
create policy "sessions_select_own" on public.sessions
  for select to authenticated using ((select auth.uid()) = user_id);
create policy "sessions_insert_own" on public.sessions
  for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "sessions_update_own" on public.sessions
  for update to authenticated using ((select auth.uid()) = user_id)
                              with check ((select auth.uid()) = user_id);
create policy "sessions_delete_own" on public.sessions
  for delete to authenticated using ((select auth.uid()) = user_id);

-- gifts
create policy "gifts_select_own" on public.gifts
  for select to authenticated using ((select auth.uid()) = user_id);
create policy "gifts_insert_own" on public.gifts
  for insert to authenticated with check ((select auth.uid()) = user_id);
create policy "gifts_update_own" on public.gifts
  for update to authenticated using ((select auth.uid()) = user_id)
                              with check ((select auth.uid()) = user_id);
create policy "gifts_delete_own" on public.gifts
  for delete to authenticated using ((select auth.uid()) = user_id);

-- למשתמש שלא מחובר (anon) אין שום policy, ולכן אין לו גישה לשום שורה.

-- הרשאות גישה דרך ה-API: רק למשתמשים מחוברים (גם אם בפרויקט כבוי "Grant API access to new tables automatically").
grant usage on schema public to authenticated;
grant select, insert, update, delete on
  public.user_preferences, public.encouragements, public.prayers, public.sessions, public.gifts
  to authenticated;
revoke all on
  public.user_preferences, public.encouragements, public.prayers, public.sessions, public.gifts
  from anon;


-- ============================================================================
--  טריגר: יצירת שורת העדפות אוטומטית לכל משתמש חדש (גם לאורח)
-- ============================================================================
create or replace function public.handle_new_user()
returns trigger
language plpgsql
security definer
set search_path = ''
as $$
begin
  insert into public.user_preferences (user_id)
  values (new.id)
  on conflict (user_id) do nothing;
  return new;
end;
$$;

create trigger on_auth_user_created
  after insert on auth.users
  for each row execute function public.handle_new_user();


-- ============================================================================
--  RPC 1: "התגשם / קיבלתי מתנה!"
--  מעדכן את התפילה ויוצר מתנה מקושרת, בפעולה אחת (אטומית).
--  security invoker: הפונקציה רצה בהרשאות המשתמש, כך שה-RLS ממשיך לחול.
-- ============================================================================
create or replace function public.mark_prayer_answered(
  p_prayer_id    uuid,
  p_title        text default null,
  p_description  text default null,
  p_category     text default null,
  p_received_on  date default null
)
returns public.gifts
language plpgsql
security invoker
set search_path = ''
as $$
declare
  v_prayer public.prayers;
  v_gift   public.gifts;
begin
  update public.prayers
     set status = 'answered',
         answered_at = now(),
         is_in_heart = false
   where id = p_prayer_id
     and user_id = auth.uid()
     and status <> 'answered'
  returning * into v_prayer;

  if not found then
    raise exception 'prayer_not_found_or_already_answered';
  end if;

  insert into public.gifts (user_id, title, description, category, received_on, prayer_id)
  values (
    auth.uid(),
    coalesce(nullif(btrim(p_title), ''), v_prayer.title),
    p_description,
    coalesce(p_category, v_prayer.tag),
    coalesce(p_received_on, current_date),
    v_prayer.id
  )
  returning * into v_gift;

  return v_gift;
end;
$$;

revoke execute on function public.mark_prayer_answered(uuid, text, text, text, date) from public, anon;
grant  execute on function public.mark_prayer_answered(uuid, text, text, text, date) to authenticated;


-- ============================================================================
--  RPC 2: "הזכר לי מתנה מהעבר"
--  מתנה אקראית מלפני שבוע לפחות; אם אין כזאת, מתנה אקראית כלשהי.
-- ============================================================================
create or replace function public.get_random_past_gift()
returns setof public.gifts
language sql
stable
security invoker
set search_path = ''
as $$
  select *
    from public.gifts
   where user_id = auth.uid()
   order by (received_on <= current_date - 7) desc, random()
   limit 1;
$$;

revoke execute on function public.get_random_past_gift() from public, anon;
grant  execute on function public.get_random_past_gift() to authenticated;

-- ============================================================================
--  RPC 3: "מחיקת החשבון וכל התוכן" — המשתמש מוחק את עצמו.
--  כל הטבלאות נמחקות אוטומטית (on delete cascade).
--  security definer: רק הפונקציה עצמה מורשית למחוק מ-auth.users, ורק את המשתמש שקרא לה.
-- ============================================================================
create or replace function public.delete_my_account()
returns void
language plpgsql
security definer
set search_path = ''
as $$
declare
  v_uid uuid := auth.uid();
begin
  if v_uid is null then
    raise exception 'not_authenticated';
  end if;
  delete from auth.users where id = v_uid;
end;
$$;

revoke execute on function public.delete_my_account() from public, anon;
grant  execute on function public.delete_my_account() to authenticated;

-- סוף הקובץ

-- ============================================================================
--  דופק: פונקציה ריקה שהבנייה האוטומטית ב-GitHub קוראת לה כל 3 ימים,
--  כדי ש-Supabase לא ישהה את הפרויקט בתוכנית החינמית. לא חושפת שום מידע.
-- ============================================================================
create or replace function public.keepalive()
returns integer
language sql
stable
security invoker
set search_path = ''
as $$ select 1 $$;
revoke execute on function public.keepalive() from public;
grant execute on function public.keepalive() to anon, authenticated;
