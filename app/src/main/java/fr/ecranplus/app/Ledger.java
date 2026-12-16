package fr.ecranplus.app;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Calendar;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Registre local des points et des journées.
 * Règles :
 *  - 1 point par minute écoulée tant que le temps d'écran du jour reste sous (ou égal à) l'objectif ;
 *  - plus aucun point dès que l'objectif est dépassé ;
 *  - +60 points de bonus quand la journée se termine sous l'objectif ;
 *  - série = jours consécutifs réussis (aujourd'hui compte tant qu'il est sous l'objectif).
 * Tout est stocké dans SharedPreferences, sur le téléphone uniquement.
 */
public final class Ledger {
    private Ledger() {}

    public static final int DEFAULT_GOAL_MIN = 180;
    public static final int MIN_GOAL_MIN = 30;
    public static final int MAX_GOAL_MIN = 720;
    public static final int GOAL_STEP_MIN = 15;
    public static final int BONUS_POINTS = 60;

    private static final String PREFS = "ecranplus_prefs";
    private static final String KEY_GOAL = "goal_min";
    private static final String KEY_TOTAL = "total_points";
    private static final String KEY_DAYS = "days";
    private static final String KEY_MONITORING = "monitoring";
    private static final String KEY_USAGE_PROMPTED = "usage_prompted";
    private static final String KEY_NOTIF_ASKED = "notif_asked";
    private static final String KEY_PENDING_BONUS = "pending_bonus";

    /** Une journée : temps d'écran observé, objectif, points crédités, bonus. */
    public static final class Day {
        public String date = "";
        public long screenMs;
        public int goalMin = DEFAULT_GOAL_MIN;
        public int points;
        public int creditedMin;
        public int bonus;
        public boolean finalized;
        public boolean success;
        public boolean hasData;
        // Champs d'affichage (non persistés).
        public String label = "";
        public boolean isToday;
    }

    /** Instantané complet pour l'interface. */
    public static final class Snapshot {
        public boolean permission;
        public long now;
        public long screenMs;
        public int goalMin = DEFAULT_GOAL_MIN;
        public int pointsToday;
        public long totalPoints;
        public int streak;
        public boolean over;
        public boolean onTrack = true;
        public int elapsedMin;
        public boolean sawBonus;
        public List<Day> week = new ArrayList<>();
    }

    // ------------------------------------------------------------------ préférences

    private static SharedPreferences prefs(Context ctx) {
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static int clampGoal(int value) {
        if (value < MIN_GOAL_MIN) {
            return MIN_GOAL_MIN;
        }
        if (value > MAX_GOAL_MIN) {
            return MAX_GOAL_MIN;
        }
        return value;
    }

    public static int getGoalMin(Context ctx) {
        return clampGoal(prefs(ctx).getInt(KEY_GOAL, DEFAULT_GOAL_MIN));
    }

    public static void setGoalMin(Context ctx, int value) {
        prefs(ctx).edit().putInt(KEY_GOAL, clampGoal(value)).apply();
    }

    public static boolean isMonitoringEnabled(Context ctx) {
        return prefs(ctx).getBoolean(KEY_MONITORING, true);
    }

    public static void setMonitoringEnabled(Context ctx, boolean enabled) {
        prefs(ctx).edit().putBoolean(KEY_MONITORING, enabled).apply();
    }

    public static boolean wasUsagePrompted(Context ctx) {
        return prefs(ctx).getBoolean(KEY_USAGE_PROMPTED, false);
    }

    public static void setUsagePrompted(Context ctx) {
        prefs(ctx).edit().putBoolean(KEY_USAGE_PROMPTED, true).apply();
    }

    public static boolean wasNotificationAsked(Context ctx) {
        return prefs(ctx).getBoolean(KEY_NOTIF_ASKED, false);
    }

    public static void setNotificationAsked(Context ctx) {
        prefs(ctx).edit().putBoolean(KEY_NOTIF_ASKED, true).apply();
    }

    // ------------------------------------------------------------------ JSON

    private static Day fromJson(JSONObject o) {
        Day d = new Day();
        d.date = o.optString("d", "");
        d.screenMs = o.optLong("s", 0L);
        d.goalMin = o.optInt("g", DEFAULT_GOAL_MIN);
        d.points = o.optInt("p", 0);
        d.creditedMin = o.optInt("c", 0);
        d.bonus = o.optInt("b", 0);
        d.finalized = o.optBoolean("f", false);
        d.success = o.optBoolean("ok", false);
        d.hasData = true;
        return d;
    }

    private static JSONObject toJson(Day d) throws Exception {
        JSONObject o = new JSONObject();
        o.put("d", d.date);
        o.put("s", d.screenMs);
        o.put("g", d.goalMin);
        o.put("p", d.points);
        o.put("c", d.creditedMin);
        o.put("b", d.bonus);
        o.put("f", d.finalized);
        o.put("ok", d.success);
        return o;
    }

    private static Calendar dayCalendarFor(String key, TimeZone tz) {
        try {
            java.text.SimpleDateFormat format = new java.text.SimpleDateFormat("yyyy-MM-dd", Locale.US);
            format.setTimeZone(tz);
            java.util.Date parsed = format.parse(key);
            if (parsed == null) {
                return null;
            }
            Calendar cal = Calendar.getInstance(tz);
            cal.setTime(parsed);
            cal.set(Calendar.HOUR_OF_DAY, 0);
            cal.set(Calendar.MINUTE, 0);
            cal.set(Calendar.SECOND, 0);
            cal.set(Calendar.MILLISECOND, 0);
            return cal;
        } catch (Exception e) {
            return null;
        }
    }

    public static String dateKey(Calendar cal) {
        return String.format(Locale.US, "%04d-%02d-%02d",
                cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1, cal.get(Calendar.DAY_OF_MONTH));
    }

    public static String dayLetter(Calendar cal) {
        switch (cal.get(Calendar.DAY_OF_WEEK)) {
            case Calendar.MONDAY:
                return "L";
            case Calendar.TUESDAY:
                return "M";
            case Calendar.WEDNESDAY:
                return "M";
            case Calendar.THURSDAY:
                return "J";
            case Calendar.FRIDAY:
                return "V";
            case Calendar.SATURDAY:
                return "S";
            default:
                return "D";
        }
    }

    // ------------------------------------------------------------------ moteur

    /**
     * Synchronise le registre avec l'heure actuelle et le temps d'écran réel.
     * Appelé chaque seconde par l'activité et toutes les 5 secondes par le service.
     */
    public static synchronized Snapshot sync(Context ctx, long now) {
        SharedPreferences sp = prefs(ctx);
        int goalMin = clampGoal(sp.getInt(KEY_GOAL, DEFAULT_GOAL_MIN));
        long total = sp.getLong(KEY_TOTAL, 0L);

        LinkedHashMap<String, Day> days = new LinkedHashMap<>();
        try {
            JSONArray arr = new JSONArray(sp.getString(KEY_DAYS, "[]"));
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                Day d = fromJson(o);
                if (!d.date.isEmpty()) {
                    days.put(d.date, d);
                }
            }
        } catch (Exception ignored) {
        }

        TimeZone tz = TimeZone.getDefault();
        Calendar cal = Calendar.getInstance(tz);
        cal.setTimeInMillis(now);
        Calendar startCal = (Calendar) cal.clone();
        startCal.set(Calendar.HOUR_OF_DAY, 0);
        startCal.set(Calendar.MINUTE, 0);
        startCal.set(Calendar.SECOND, 0);
        startCal.set(Calendar.MILLISECOND, 0);
        long dayStart = startCal.getTimeInMillis();
        String today = dateKey(startCal);

        boolean permission = UsageReader.hasPermission(ctx);
        int elapsedMin = (int) Math.max(0L, Math.min(1440L, (now - dayStart) / 60000L));

        // 1) Finaliser les journées passées : dernier temps d'écran connu + bonus éventuel.
        //    Si le service n'a pas tourné, on relit le temps d'écran réel des 3 derniers jours.
        boolean newBonus = false;
        String newBonusDate = null;
        Calendar recentLimit = (Calendar) startCal.clone();
        recentLimit.add(Calendar.DAY_OF_YEAR, -3);
        for (Day d : days.values()) {
            if (d.date.compareTo(today) < 0 && !d.finalized) {
                if (permission) {
                    Calendar dayCal = dayCalendarFor(d.date, tz);
                    if (dayCal != null && !dayCal.before(recentLimit)) {
                        long dayEnd = dayCal.getTimeInMillis() + 24L * 3600_000L;
                        long real = UsageReader.screenMsBetween(ctx, dayCal.getTimeInMillis(), Math.min(dayEnd, now));
                        if (real > d.screenMs) {
                            d.screenMs = real;
                        }
                    }
                }
                d.finalized = true;
                d.success = d.screenMs <= d.goalMin * 60000L;
                if (d.success) {
                    d.bonus = BONUS_POINTS;
                    total += BONUS_POINTS;
                    newBonus = true;
                    newBonusDate = d.date;
                }
            }
        }

        long liveMs = permission ? UsageReader.screenMsBetween(ctx, dayStart, now) : 0L;

        // 2) Journée en cours.
        Day td = days.get(today);
        if (td == null) {
            td = new Day();
            td.date = today;
            days.put(today, td);
        }
        td.goalMin = goalMin;
        if (permission) {
            td.screenMs = Math.max(td.screenMs, liveMs);
        }
        long goalMs = goalMin * 60000L;
        boolean over = td.screenMs > goalMs;
        if (permission) {
            if (!over) {
                if (elapsedMin > td.creditedMin) {
                    int delta = elapsedMin - td.creditedMin;
                    td.points += delta;
                    td.creditedMin = elapsedMin;
                    total += delta;
                }
                td.success = true;
            } else {
                td.success = false;
            }
        }

        // 3) Garder au maximum 60 journées.
        while (days.size() > 60) {
            String oldest = days.keySet().iterator().next();
            days.remove(oldest);
        }

        // 4) Série de jours réussis : aujourd'hui compte s'il est encore sous l'objectif,
        //    puis on enchaîne sur les journées finalisées réussies juste avant.
        int streak = 0;
        boolean todayCounts = permission ? !over : td.success;
        if (todayCounts) {
            streak = 1;
        }
        Calendar walk = (Calendar) startCal.clone();
        walk.add(Calendar.DAY_OF_YEAR, -1);
        for (int i = 0; i < 3660; i++) {
            Day d = days.get(dateKey(walk));
            if (d == null || !d.finalized || !d.success) {
                break;
            }
            streak++;
            walk.add(Calendar.DAY_OF_YEAR, -1);
        }

        // 5) Historique des 7 derniers jours, du plus ancien à aujourd'hui.
        List<Day> week = new ArrayList<>(7);
        for (int i = 6; i >= 0; i--) {
            Calendar c = (Calendar) startCal.clone();
            c.add(Calendar.DAY_OF_YEAR, -i);
            String key = dateKey(c);
            Day out = new Day();
            out.date = key;
            out.label = dayLetter(c);
            out.isToday = key.equals(today);
            if (out.isToday) {
                out.screenMs = td.screenMs;
                out.goalMin = td.goalMin;
                out.points = td.points;
                out.hasData = permission || td.screenMs > 0L || td.creditedMin > 0;
                out.success = !over;
            } else {
                Day stored = days.get(key);
                if (stored != null) {
                    out.screenMs = stored.screenMs;
                    out.goalMin = stored.goalMin;
                    out.points = stored.points;
                    out.bonus = stored.bonus;
                    out.finalized = stored.finalized;
                    out.hasData = true;
                    out.success = stored.finalized
                            ? stored.success
                            : stored.screenMs <= stored.goalMin * 60000L;
                } else {
                    out.hasData = false;
                }
            }
            week.add(out);
        }

        // 6) Persistance locale.
        JSONArray outArr = new JSONArray();
        for (Day d : days.values()) {
            try {
                outArr.put(toJson(d));
            } catch (Exception ignored) {
            }
        }
        SharedPreferences.Editor ed = sp.edit();
        ed.putLong(KEY_TOTAL, total);
        ed.putString(KEY_DAYS, outArr.toString());
        if (newBonus && newBonusDate != null) {
            ed.putString(KEY_PENDING_BONUS, newBonusDate + "|" + streak);
        }
        ed.apply();

        Snapshot s = new Snapshot();
        s.permission = permission;
        s.now = now;
        s.screenMs = td.screenMs;
        s.goalMin = goalMin;
        s.pointsToday = td.points;
        s.totalPoints = total;
        s.streak = streak;
        s.over = over;
        s.onTrack = !over;
        s.elapsedMin = elapsedMin;
        s.sawBonus = newBonus;
        s.week = week;
        return s;
    }

    /** Retourne "AAAA-MM-JJ|série" du bonus en attente, puis l'efface (une seule lecture). */
    public static synchronized String takePendingBonus(Context ctx) {
        SharedPreferences sp = prefs(ctx);
        String value = sp.getString(KEY_PENDING_BONUS, null);
        if (value != null && !value.isEmpty()) {
            sp.edit().remove(KEY_PENDING_BONUS).apply();
            return value;
        }
        return null;
    }
}
