package org.telegram.messenger;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Inexact alarm wakeup receiver used as a Doze/OEM-standby companion to JobScheduler
 * so background KronoGram update checks run reliably at the configured interval even when
 * the app remains closed.
 */
public class KronoUpdateAlarmReceiver extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (context == null || intent == null) {
            return;
        }
        if (!KronoUpdater.ACTION_ALARM_CHECK.equals(intent.getAction())) {
            return;
        }
        if (KronoConfig.isPlayBuild()) {
            return;
        }
        PendingResult pendingResult = goAsync();
        KronoUpdater.onAlarmWakeup(context.getApplicationContext(), pendingResult);
    }
}
