package fr.ecranplus.app;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/** Relance le suivi en arrière-plan au démarrage du téléphone ou après une mise à jour. */
public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) {
            return;
        }
        String action = intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(action)
                || Intent.ACTION_MY_PACKAGE_REPLACED.equals(action)
                || "android.intent.action.QUICKBOOT_POWERON".equals(action)) {
            if (Ledger.isMonitoringEnabled(context) && UsageReader.hasPermission(context)) {
                MonitorService.start(context);
            }
        }
    }
}
