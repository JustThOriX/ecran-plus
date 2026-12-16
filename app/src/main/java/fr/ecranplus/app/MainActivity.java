package fr.ecranplus.app;

import android.Manifest;
import android.app.Activity;
import android.app.Dialog;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.widget.ScrollView;
import android.widget.Switch;
import android.widget.TextView;

import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.core.view.WindowInsetsControllerCompat;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Écran principal d'Écran+ : temps d'écran en direct, objectif, points, niveau, série et historique. */
public class MainActivity extends Activity {
    private static final int REQ_NOTIFICATIONS = 41;
    private static final int COLOR_CYAN = 0xFF00E5FF;
    private static final int COLOR_RED = 0xFFFF4D6D;
    private static final int COLOR_MUTED = 0xFF7E97A3;
    private static final int COLOR_AMBER = 0xFFFFC857;
    private static final int COLOR_TEXT = 0xFFEAF7FC;

    private View root;
    private ScrollView scroll;
    private View permissionCard;
    private TextView btnSettings;
    private TextView btnGrant;
    private TextView btnGoal;
    private TextView statusPill;
    private TextView tvDate;
    private TextView tvScreenTime;
    private TextView tvSubStatus;
    private TextView tvAlert;
    private TextView tvGoal;
    private TextView tvGoalPct;
    private TextView tvGoalDetail;
    private TextView tvPointsToday;
    private TextView tvTotalPoints;
    private TextView tvLevelName;
    private TextView tvLevelTitle;
    private TextView tvLevelPts;
    private TextView tvNextLevel;
    private TextView tvStreak;
    private TextView tvStreakNote;
    private TextView levelUpBanner;
    private RingGaugeView ring;
    private HudProgressBar progressGoal;
    private HudProgressBar progressLevel;
    private HistoryChartView historyChart;
    private PointsFxView pointsFx;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            refresh();
            handler.postDelayed(this, 1000L);
        }
    };
    private final Runnable hideLevelUp = new Runnable() {
        @Override
        public void run() {
            if (levelUpBanner == null) {
                return;
            }
            levelUpBanner.animate().cancel();
            levelUpBanner.animate()
                    .alpha(0f)
                    .setDuration(450L)
                    .withEndAction(() -> levelUpBanner.setVisibility(View.GONE))
                    .start();
        }
    };

    private boolean serviceRequested = false;
    private boolean firstRefreshDone = false;
    private int lastPoints = -1;
    private int lastLevel = -1;
    private int lastPillMode = -1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        Window window = getWindow();
        window.setStatusBarColor(Color.TRANSPARENT);
        window.setNavigationBarColor(Color.TRANSPARENT);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            WindowManager.LayoutParams attrs = window.getAttributes();
            attrs.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES;
            window.setAttributes(attrs);
        }
        WindowInsetsControllerCompat controller = WindowCompat.getInsetsController(window, window.getDecorView());
        controller.setAppearanceLightStatusBars(false);
        controller.setAppearanceLightNavigationBars(false);

        setContentView(R.layout.activity_main);
        bindViews();

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets bars = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            scroll.setPadding(0, bars.top, 0, bars.bottom);
            return insets;
        });

        btnGrant.setOnClickListener(v -> openUsageSettings());
        btnGoal.setOnClickListener(v -> showSettingsDialog());
        btnSettings.setOnClickListener(v -> showSettingsDialog());

        // Première demande de l'accès à l'usage, au premier lancement.
        if (!UsageReader.hasPermission(this) && !Ledger.wasUsagePrompted(this)) {
            Ledger.setUsagePrompted(this);
            root.postDelayed(this::openUsageSettings, 550L);
        }
    }

    private void bindViews() {
        root = findViewById(R.id.root);
        scroll = findViewById(R.id.scroll);
        permissionCard = findViewById(R.id.permissionCard);
        btnSettings = findViewById(R.id.btnSettings);
        btnGrant = findViewById(R.id.btnGrant);
        btnGoal = findViewById(R.id.btnGoal);
        statusPill = findViewById(R.id.statusPill);
        tvDate = findViewById(R.id.tvDate);
        tvScreenTime = findViewById(R.id.tvScreenTime);
        tvSubStatus = findViewById(R.id.tvSubStatus);
        tvAlert = findViewById(R.id.tvAlert);
        tvGoal = findViewById(R.id.tvGoal);
        tvGoalPct = findViewById(R.id.tvGoalPct);
        tvGoalDetail = findViewById(R.id.tvGoalDetail);
        tvPointsToday = findViewById(R.id.tvPointsToday);
        tvTotalPoints = findViewById(R.id.tvTotalPoints);
        tvLevelName = findViewById(R.id.tvLevelName);
        tvLevelTitle = findViewById(R.id.tvLevelTitle);
        tvLevelPts = findViewById(R.id.tvLevelPts);
        tvNextLevel = findViewById(R.id.tvNextLevel);
        tvStreak = findViewById(R.id.tvStreak);
        tvStreakNote = findViewById(R.id.tvStreakNote);
        levelUpBanner = findViewById(R.id.levelUpBanner);
        ring = findViewById(R.id.ring);
        progressGoal = findViewById(R.id.progressGoal);
        progressLevel = findViewById(R.id.progressLevel);
        historyChart = findViewById(R.id.historyChart);
        pointsFx = findViewById(R.id.pointsFx);
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.removeCallbacks(ticker);
        handler.post(ticker);
        if (Ledger.isMonitoringEnabled(this) && UsageReader.hasPermission(this)) {
            MonitorService.start(this);
            serviceRequested = true;
        }
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
    }

    // ------------------------------------------------------------------ ouverture des réglages d'usage

    private void openUsageSettings() {
        try {
            Intent intent = new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS);
            intent.setData(Uri.parse("package:" + getPackageName()));
            startActivity(intent);
            return;
        } catch (Exception ignored) {
        }
        try {
            startActivity(new Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS));
            return;
        } catch (Exception ignored) {
        }
        try {
            startActivity(new Intent(Settings.ACTION_SETTINGS));
        } catch (Exception ignored) {
        }
    }

    private void maybeAskNotifications() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            return;
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS)
                == PackageManager.PERMISSION_GRANTED) {
            return;
        }
        if (Ledger.wasNotificationAsked(this)) {
            return;
        }
        Ledger.setNotificationAsked(this);
        try {
            requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, REQ_NOTIFICATIONS);
        } catch (Exception ignored) {
        }
    }

    // ------------------------------------------------------------------ rafraîchissement en direct

    private void refresh() {
        long now = System.currentTimeMillis();
        Ledger.Snapshot s = Ledger.sync(this, now);
        boolean perm = s.permission;
        int goalMin = s.goalMin;
        long goalMs = Math.max(1L, goalMin * 60000L);
        float ratio = (float) s.screenMs / (float) goalMs;
        int pct = Math.round(Math.max(0f, Math.min(1f, ratio)) * 100f);
        boolean over = perm && s.over;

        permissionCard.setVisibility(perm ? View.GONE : View.VISIBLE);
        if (perm) {
            maybeAskNotifications();
            if (Ledger.isMonitoringEnabled(this) && !serviceRequested) {
                MonitorService.start(this);
                serviceRequested = true;
            }
        }

        // Pastille d'état
        int pillMode = !perm ? 0 : (over ? 2 : 1);
        if (pillMode != lastPillMode) {
            lastPillMode = pillMode;
            if (pillMode == 2) {
                statusPill.setBackgroundResource(R.drawable.bg_pill_alert);
            } else {
                statusPill.setBackgroundResource(R.drawable.bg_pill);
            }
        }

        tvDate.setText(Fmt.dateLabel(now));
        tvGoal.setText(Fmt.goalLabel(goalMin));

        if (!perm) {
            statusPill.setText("● ACCÈS REQUIS");
            statusPill.setTextColor(COLOR_AMBER);
            tvScreenTime.setText("00:00:00");
            tvScreenTime.setTextColor(COLOR_MUTED);
            tvSubStatus.setText("Accès au temps d'écran requis");
            tvSubStatus.setTextColor(COLOR_AMBER);
            tvAlert.setVisibility(View.GONE);
            ring.setState(0f, false);
            progressGoal.setState(0f, false);
            tvGoalPct.setText("0 % de l'objectif");
            tvGoalDetail.setText("En attente d'accès");
            tvGoalDetail.setTextColor(COLOR_MUTED);
            ring.setContentDescription("Jauge de temps d'écran : en attente de l'autorisation");
            progressGoal.setContentDescription("Progression de l'objectif : en attente de l'autorisation");
        } else if (over) {
            long diff = s.screenMs - goalMs;
            statusPill.setText("● OBJECTIF DÉPASSÉ");
            statusPill.setTextColor(COLOR_RED);
            tvScreenTime.setText(Fmt.clock(s.screenMs));
            tvScreenTime.setTextColor(COLOR_TEXT);
            tvSubStatus.setText("Objectif dépassé de " + Fmt.durationFromMs(diff));
            tvSubStatus.setTextColor(COLOR_RED);
            tvAlert.setVisibility(View.VISIBLE);
            ring.setState(1f, true);
            progressGoal.setState(1f, true);
            tvGoalPct.setText(pct + " % de l'objectif");
            tvGoalDetail.setText("+" + Fmt.durationFromMs(diff) + " au-dessus");
            tvGoalDetail.setTextColor(COLOR_RED);
            ring.setContentDescription("Jauge de temps d'écran : objectif dépassé de " + Fmt.durationFromMs(diff));
            progressGoal.setContentDescription("Progression de l'objectif : dépassé");
        } else {
            long remaining = Math.max(0L, goalMs - s.screenMs);
            statusPill.setText("● SUIVI EN DIRECT");
            statusPill.setTextColor(COLOR_CYAN);
            tvScreenTime.setText(Fmt.clock(s.screenMs));
            tvScreenTime.setTextColor(COLOR_TEXT);
            tvSubStatus.setText(remaining < 60000L
                    ? "Objectif presque atteint"
                    : "Encore " + Fmt.durationFromMs(remaining) + " avant l'objectif");
            tvSubStatus.setTextColor(COLOR_CYAN);
            tvAlert.setVisibility(View.GONE);
            ring.setState(ratio, false);
            progressGoal.setState(ratio, false);
            tvGoalPct.setText(pct + " % de l'objectif");
            tvGoalDetail.setText(Fmt.remainingLabel(remaining));
            tvGoalDetail.setTextColor(COLOR_CYAN);
            ring.setContentDescription("Jauge de temps d'écran : " + pct + " % de l'objectif");
            progressGoal.setContentDescription("Progression de l'objectif : " + pct + " %");
        }

        // Points et niveau
        tvPointsToday.setText(Fmt.group(s.pointsToday));
        tvTotalPoints.setText(Fmt.group(s.totalPoints));
        int levelIndex = Levels.indexFor(s.totalPoints);
        tvLevelName.setText("NIV. " + (levelIndex + 1) + " · "
                + Levels.TITLES[levelIndex].toUpperCase(Locale.FRENCH));
        tvLevelTitle.setText("NIVEAU " + (levelIndex + 1) + " · "
                + Levels.TITLES[levelIndex].toUpperCase(Locale.FRENCH));
        if (Levels.isMax(s.totalPoints)) {
            tvLevelPts.setText("MAX · " + Fmt.group(s.totalPoints) + " pts");
            progressLevel.setState(1f, false);
            tvNextLevel.setText("Niveau maximal atteint · Légende");
        } else {
            long next = Levels.nextThreshold(s.totalPoints);
            tvLevelPts.setText(Fmt.group(s.totalPoints) + " / " + Fmt.group(next) + " pts");
            progressLevel.setState(Levels.levelProgress(s.totalPoints), false);
            tvNextLevel.setText("Prochain niveau : " + Levels.nextTitle(s.totalPoints)
                    + " (" + Fmt.group(next) + " pts)");
        }
        int levelPct = Math.round(Levels.levelProgress(s.totalPoints) * 100f);
        progressLevel.setContentDescription("Progression du niveau : " + levelPct + " %");

        // Série
        tvStreak.setText(s.streak + (s.streak > 1 ? " jours" : " jour"));
        if (!perm) {
            tvStreakNote.setText("Autorise l'accès pour suivre la série");
        } else if (over) {
            tvStreakNote.setText("Objectif dépassé aujourd'hui · la série repart demain");
        } else {
            tvStreakNote.setText("Bonus +" + Ledger.BONUS_POINTS + " pts à minuit si l'objectif est tenu");
        }

        // Historique 7 jours
        List<HistoryChartView.Bar> bars = new ArrayList<>(7);
        StringBuilder desc = new StringBuilder("Historique des 7 derniers jours. ");
        for (Ledger.Day d : s.week) {
            HistoryChartView.Bar bar = new HistoryChartView.Bar();
            bar.label = d.label;
            bar.valueMs = d.screenMs;
            bar.goalMin = d.goalMin;
            bar.hasData = d.hasData;
            bar.success = d.success;
            bar.isToday = d.isToday;
            bars.add(bar);
            if (d.hasData) {
                desc.append(d.isToday ? "aujourd'hui " : "jour ").append(d.label).append(' ')
                        .append(Fmt.durationFromMs(d.screenMs))
                        .append(d.success ? " sous l'objectif. " : " objectif dépassé. ");
            } else {
                desc.append("jour ").append(d.label).append(" sans données. ");
            }
        }
        historyChart.setData(bars, goalMin);
        historyChart.setContentDescription(desc.toString());

        // Animations : points gagnés et passage de niveau
        if (firstRefreshDone) {
            if (perm && s.pointsToday > lastPoints) {
                int gain = s.pointsToday - lastPoints;
                if (gain >= 1 && gain <= 5) {
                    triggerPointFx(gain);
                }
            }
            if (levelIndex > lastLevel) {
                showLevelUp(Levels.TITLES[levelIndex], levelIndex + 1);
            }
        }
        lastPoints = s.pointsToday;
        lastLevel = levelIndex;
        firstRefreshDone = true;
    }

    private void triggerPointFx(int gain) {
        int[] pLoc = new int[2];
        int[] rLoc = new int[2];
        tvPointsToday.getLocationOnScreen(pLoc);
        root.getLocationOnScreen(rLoc);
        float x = pLoc[0] - rLoc[0] + tvPointsToday.getWidth() / 2f;
        float y = pLoc[1] - rLoc[1] + tvPointsToday.getHeight() / 2f;
        if (y < 0 || y > root.getHeight()) {
            return;
        }
        pointsFx.burst(x, y, "+" + gain, COLOR_CYAN);

        tvPointsToday.animate().cancel();
        tvPointsToday.setScaleX(1f);
        tvPointsToday.setScaleY(1f);
        tvPointsToday.animate()
                .scaleX(1.16f).scaleY(1.16f)
                .setDuration(140L)
                .setInterpolator(new DecelerateInterpolator())
                .withEndAction(() -> tvPointsToday.animate()
                        .scaleX(1f).scaleY(1f)
                        .setDuration(280L)
                        .start())
                .start();
    }

    private void showLevelUp(String title, int levelNumber) {
        levelUpBanner.setText("NIVEAU SUPÉRIEUR · " + title.toUpperCase(Locale.FRENCH));
        levelUpBanner.setVisibility(View.VISIBLE);
        levelUpBanner.animate().cancel();
        float offset = 16f * getResources().getDisplayMetrics().density;
        levelUpBanner.setAlpha(0f);
        levelUpBanner.setTranslationY(-offset);
        levelUpBanner.animate()
                .alpha(1f).translationY(0f)
                .setDuration(300L)
                .start();
        handler.removeCallbacks(hideLevelUp);
        handler.postDelayed(hideLevelUp, 3200L);

        int[] ringLoc = new int[2];
        int[] rLoc = new int[2];
        ring.getLocationOnScreen(ringLoc);
        root.getLocationOnScreen(rLoc);
        float cx = ringLoc[0] - rLoc[0] + ring.getWidth() / 2f;
        float cy = ringLoc[1] - rLoc[1] + ring.getHeight() / 2f;
        if (cy > 0 && cy < root.getHeight()) {
            pointsFx.burst(cx, cy, "NIV. " + levelNumber, COLOR_CYAN);
        }
    }

    // ------------------------------------------------------------------ boîte de dialogue des réglages

    private void showSettingsDialog() {
        final Dialog dialog = new Dialog(this);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        dialog.setContentView(R.layout.dialog_settings);

        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams lp = window.getAttributes();
            lp.dimAmount = 0.82f;
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            window.setAttributes(lp);
        }

        final int[] working = {Ledger.getGoalMin(this)};
        final TextView tvDialogGoal = dialog.findViewById(R.id.tvDialogGoal);
        final TextView btnMinus = dialog.findViewById(R.id.btnMinus);
        final TextView btnPlus = dialog.findViewById(R.id.btnPlus);
        final TextView preset2 = dialog.findViewById(R.id.preset2);
        final TextView preset3 = dialog.findViewById(R.id.preset3);
        final TextView preset4 = dialog.findViewById(R.id.preset4);
        final TextView preset6 = dialog.findViewById(R.id.preset6);
        final TextView btnValidate = dialog.findViewById(R.id.btnValidate);
        final TextView btnCancel = dialog.findViewById(R.id.btnCancel);
        final Switch switchMonitor = dialog.findViewById(R.id.switchMonitor);

        ColorStateList thumb = new ColorStateList(
                new int[][]{{android.R.attr.state_checked}, {-android.R.attr.state_checked}},
                new int[]{COLOR_CYAN, 0xFF44535B});
        ColorStateList track = new ColorStateList(
                new int[][]{{android.R.attr.state_checked}, {-android.R.attr.state_checked}},
                new int[]{0x9900E5FF, 0xFF16262F});
        switchMonitor.setThumbTintList(thumb);
        switchMonitor.setTrackTintList(track);
        switchMonitor.setChecked(Ledger.isMonitoringEnabled(this));

        final Runnable update = () -> {
            tvDialogGoal.setText(Fmt.goalLabel(working[0]));
            stylePreset(preset2, working[0] == 120);
            stylePreset(preset3, working[0] == 180);
            stylePreset(preset4, working[0] == 240);
            stylePreset(preset6, working[0] == 360);
        };

        btnMinus.setOnClickListener(v -> {
            working[0] = Ledger.clampGoal(working[0] - Ledger.GOAL_STEP_MIN);
            update.run();
        });
        btnPlus.setOnClickListener(v -> {
            working[0] = Ledger.clampGoal(working[0] + Ledger.GOAL_STEP_MIN);
            update.run();
        });
        preset2.setOnClickListener(v -> {
            working[0] = 120;
            update.run();
        });
        preset3.setOnClickListener(v -> {
            working[0] = 180;
            update.run();
        });
        preset4.setOnClickListener(v -> {
            working[0] = 240;
            update.run();
        });
        preset6.setOnClickListener(v -> {
            working[0] = 360;
            update.run();
        });
        btnCancel.setOnClickListener(v -> dialog.dismiss());
        btnValidate.setOnClickListener(v -> {
            Ledger.setGoalMin(this, working[0]);
            boolean monitorOn = switchMonitor.isChecked();
            Ledger.setMonitoringEnabled(this, monitorOn);
            if (monitorOn) {
                if (UsageReader.hasPermission(this)) {
                    MonitorService.start(this);
                    serviceRequested = true;
                }
                maybeAskNotifications();
            } else {
                MonitorService.stop(this);
                serviceRequested = false;
            }
            dialog.dismiss();
            refresh();
        });

        update.run();
        dialog.show();
        Window shown = dialog.getWindow();
        if (shown != null) {
            shown.setLayout(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        }
    }

    private void stylePreset(TextView view, boolean selected) {
        Typeface base = getResources().getFont(R.font.share_tech_mono);
        if (selected) {
            view.setBackgroundResource(R.drawable.bg_button_cyan);
            view.setTextColor(0xFF021016);
            view.setTypeface(Typeface.create(base, Typeface.BOLD));
        } else {
            view.setBackgroundResource(R.drawable.bg_preset);
            view.setTextColor(COLOR_CYAN);
            view.setTypeface(Typeface.create(base, Typeface.NORMAL));
        }
    }
}
