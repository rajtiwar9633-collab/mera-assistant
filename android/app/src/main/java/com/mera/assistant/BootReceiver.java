package com.mera.assistant;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.Manifest;

public class BootReceiver extends BroadcastReceiver {
    @Override
    public void onReceive(Context context, Intent intent) {
        if (context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == 0) {
            context.startForegroundService(new Intent(context, ListenService.class));
        }
    }
}
