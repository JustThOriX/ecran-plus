package fr.ecranplus.app;

import android.app.AppOpsManager;
import android.app.usage.UsageEvents;
import android.app.usage.UsageStatsManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Process;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Lit le temps d'écran réel avec UsageStatsManager (événements d'utilisation).
 * Le temps est cumulé par session d'application au premier plan, écran allumé.
 * Écran+ ne compte ni son propre affichage, ni le lanceur, ni SystemUI.
 */
public final class UsageReader {
    private UsageReader() {}

    private static long cacheFrom = -1L;
    private static long cacheLastTs = -1L;
    private static long cacheClosedTotal = 0L;
    private static Map<String, Long> cacheResumed = null;
    private static String cacheSelf = null;
    private static String cacheHome = null;

    /** Vrai si l'autorisation spéciale « accès à l'utilisation » est accordée à Écran+. */
    public static boolean hasPermission(Context ctx) {
        try {
            AppOpsManager ops = (AppOpsManager) ctx.getSystemService(Context.APP_OPS_SERVICE);
            if (ops == null) {
                return false;
            }
            int mode = ops.checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), ctx.getPackageName());
            return mode == AppOpsManager.MODE_ALLOWED;
        } catch (Exception e) {
            return false;
        }
    }

    /** Temps d'écran cumulé entre deux instants (bornes en millisecondes). */
    public static synchronized long screenMsBetween(Context ctx, long from, long to) {
        if (to <= from || !hasPermission(ctx)) {
            return 0L;
        }
        UsageStatsManager usm = (UsageStatsManager) ctx.getSystemService(Context.USAGE_STATS_SERVICE);
        if (usm == null) {
            return 0L;
        }
        if (cacheResumed == null || cacheFrom != from || to < cacheLastTs) {
            reset(ctx, usm, from, to);
        } else if (to > cacheLastTs) {
            long since = cacheLastTs;
            processRange(usm, since, to, from, false);
            cacheLastTs = to;
        }
        long total = cacheClosedTotal;
        for (Map.Entry<String, Long> entry : cacheResumed.entrySet()) {
            if (to > entry.getValue()) {
                total += to - entry.getValue();
            }
        }
        return Math.max(0L, total);
    }

    private static void reset(Context ctx, UsageStatsManager usm, long from, long to) {
        cacheFrom = from;
        cacheLastTs = to;
        cacheClosedTotal = 0L;
        cacheResumed = new HashMap<>();
        cacheSelf = ctx.getPackageName();
        cacheHome = resolveHomePackage(ctx);
        long queryFrom = Math.max(0L, from - 24L * 3600_000L);
        processRange(usm, queryFrom, to, from, true);
    }

    private static void processRange(UsageStatsManager usm, long queryFrom, long queryTo, long dayFrom, boolean initial) {
        UsageEvents events;
        try {
            events = usm.queryEvents(queryFrom, queryTo);
        } catch (Exception e) {
            return;
        }
        if (events == null) {
            return;
        }
        UsageEvents.Event event = new UsageEvents.Event();
        while (events.hasNextEvent()) {
            events.getNextEvent(event);
            long rawTs = event.getTimeStamp();
            if (!initial && rawTs <= cacheLastTs) {
                continue;
            }
            int type = event.getEventType();
            String pkg = event.getPackageName();
            long ts = Math.min(rawTs, queryTo);

            // Extinction d'écran, verrouillage ou arrêt : on ferme toutes les sessions ouvertes.
            if (type == UsageEvents.Event.SCREEN_NON_INTERACTIVE
                    || type == UsageEvents.Event.KEYGUARD_SHOWN
                    || type == UsageEvents.Event.DEVICE_SHUTDOWN) {
                closeAll(ts);
                continue;
            }
            if (pkg == null || isExcluded(pkg)) {
                continue;
            }
            if (type == UsageEvents.Event.ACTIVITY_RESUMED) {
                long start = initial ? Math.max(ts, dayFrom) : ts;
                cacheResumed.put(pkg, start);
            } else if (type == UsageEvents.Event.ACTIVITY_PAUSED) {
                Long started = cacheResumed.remove(pkg);
                if (started != null && ts > started) {
                    cacheClosedTotal += ts - started;
                }
            }
        }
    }

    private static void closeAll(long ts) {
        for (Map.Entry<String, Long> entry : cacheResumed.entrySet()) {
            if (ts > entry.getValue()) {
                cacheClosedTotal += ts - entry.getValue();
            }
        }
        cacheResumed.clear();
    }

    private static boolean isExcluded(String pkg) {
        return pkg.equals(cacheSelf)
                || pkg.equals("android")
                || pkg.equals("com.android.systemui")
                || (cacheHome != null && pkg.equals(cacheHome));
    }

    private static String resolveHomePackage(Context ctx) {
        try {
            Intent intent = new Intent(Intent.ACTION_MAIN);
            intent.addCategory(Intent.CATEGORY_HOME);
            List<ResolveInfo> homes = ctx.getPackageManager().queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY);
            if (homes != null) {
                for (ResolveInfo info : homes) {
                    if (info == null || info.activityInfo == null) {
                        continue;
                    }
                    String pkg = info.activityInfo.packageName;
                    String cls = info.activityInfo.name != null ? info.activityInfo.name : "";
                    // FallbackHome (dans com.android.settings) n'est pas un vrai lanceur :
                    // on ne doit pas exclure l'application Réglages pour autant.
                    if (pkg.equals("com.android.settings") || cls.endsWith("FallbackHome")) {
                        continue;
                    }
                    return pkg;
                }
            }
        } catch (Exception ignored) {
        }
        return null;
    }
}
