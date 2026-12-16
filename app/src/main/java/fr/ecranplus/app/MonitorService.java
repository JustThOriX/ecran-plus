package fr.ecranplus.app;

import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.app.ServiceCompat;
import androidx.core.content.ContextCompat;

/**
 * Service de premier plan : suit le temps d'écran et crédite les points
 * toutes les 5 secondes, même quand l'application est fermée.
 */
public class MonitorService extends Service {
    public static final String CHANNEL_MONITOR = "ecranplus_monitor";
    public static final String CHANNEL_REWARD = "ecranplus_reward";
    private static final int NOTIF_ONGOING = 1001;
    private static final int NOTIF_BONUS = 1002;
    private static final long TICK_MS = 5000L;

    private Handler handler;
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            tick();
            handler.postDelayed(this, TICK_MS);
        }
    };

    public static void start(Context ctx) {
        try {
            ContextCompat.startForegroundService(ctx, new Intent(ctx, MonitorService.class));
        } catch (Exception ignored) {
        }
    }

    public static void stop(Context ctx) {
        try {
            ctx.stopService(new Intent(ctx, MonitorService.class));
        } catch (Exception ignored) {
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        handler = new Handler(Looper.getMainLooper());
        createChannels();
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        try {
            Ledger.Snapshot snapshot = Ledger.sync(this, System.currentTimeMillis());
            ServiceCompat.startForeground(this, NOTIF_ONGOING, buildOngoing(buildText(snapshot)),
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE);
        } catch (Exception e) {
            stopSelf();
            return START_NOT_STICKY;
        }
        handler.removeCallbacks(ticker);
        handler.post(ticker);
        return START_STICKY;
    }

    private void tick() {
        if (!Ledger.isMonitoringEnabled(this)) {
            stopSelf();
            return;
        }
        Ledger.Snapshot snapshot = Ledger.sync(this, System.currentTimeMillis());
        try {
            NotificationManagerCompat nm = NotificationManagerCompat.from(this);
            if (nm.areNotificationsEnabled()) {
                nm.notify(NOTIF_ONGOING, buildOngoing(buildText(snapshot)));
            }
        } catch (Exception ignored) {
        }
        String pending = Ledger.takePendingBonus(this);
        if (pending != null) {
            showBonus(pending);
        }
    }

    private String buildText(Ledger.Snapshot s) {
        if (!s.permission) {
            return "Autorise l'accès à l'usage pour compter tes points.";
        }
        return "Aujourd'hui : " + Fmt.durationFromMs(s.screenMs)
                + " · " + Fmt.group(s.pointsToday) + " pts"
                + " · Total " + Fmt.group(s.totalPoints) + " pts";
    }

    private android.app.Notification buildOngoing(String text) {
        Intent open = new Intent(this, MainActivity.class);
        open.setFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        PendingIntent pi = PendingIntent.getActivity(this, 0, open,
                PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new NotificationCompat.Builder(this, CHANNEL_MONITOR)
                .setSmallIcon(R.drawable.ic_stat_ecran)
                .setContentTitle("Écran+ · suivi en direct")
                .setContentText(text)
                .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(pi)
                .setOngoing(true)
                .setOnlyAlertOnce(true)
                .setSilent(true)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
                .build();
    }

    private void showBonus(String pending) {
        try {
            NotificationManagerCompat nm = NotificationManagerCompat.from(this);
            if (!nm.areNotificationsEnabled()) {
                return;
            }
            String[] parts = pending.split("\\|");
            String date = parts.length > 0 ? parts[0] : "";
            int streak = 1;
            if (parts.length > 1) {
                try {
                    streak = Integer.parseInt(parts[1]);
                } catch (Exception ignored) {
                }
            }
            String pretty = date;
            String[] ymd = date.split("-");
            if (ymd.length == 3) {
                pretty = ymd[2] + "/" + ymd[1];
            }
            String text = "Objectif tenu le " + pretty + " · +" + Ledger.BONUS_POINTS
                    + " pts bonus · Série : " + streak + (streak > 1 ? " jours" : " jour");
            Intent open = new Intent(this, MainActivity.class);
            PendingIntent pi = PendingIntent.getActivity(this, 1, open,
                    PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
            android.app.Notification n = new NotificationCompat.Builder(this, CHANNEL_REWARD)
                    .setSmallIcon(R.drawable.ic_stat_ecran)
                    .setContentTitle("Journée réussie ! +" + Ledger.BONUS_POINTS + " pts")
                    .setContentText(text)
                    .setStyle(new NotificationCompat.BigTextStyle().bigText(text))
                    .setContentIntent(pi)
                    .setAutoCancel(true)
                    .setPriority(NotificationCompat.PRIORITY_DEFAULT)
                    .build();
            nm.notify(NOTIF_BONUS, n);
        } catch (Exception ignored) {
        }
    }

    private void createChannels() {
        NotificationManager nm = (NotificationManager) getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) {
            return;
        }
        NotificationChannel monitor = new NotificationChannel(CHANNEL_MONITOR, "Suivi en direct",
                NotificationManager.IMPORTANCE_LOW);
        monitor.setDescription("Temps d'écran et points du jour");
        monitor.setShowBadge(false);
        monitor.setSound(null, null);
        nm.createNotificationChannel(monitor);

        NotificationChannel reward = new NotificationChannel(CHANNEL_REWARD, "Bonus de journée",
                NotificationManager.IMPORTANCE_DEFAULT);
        reward.setDescription("Bonus quand la journée se termine sous l'objectif");
        nm.createNotificationChannel(reward);
    }

    @Override
    public void onDestroy() {
        if (handler != null) {
            handler.removeCallbacks(ticker);
        }
        super.onDestroy();
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }
}
