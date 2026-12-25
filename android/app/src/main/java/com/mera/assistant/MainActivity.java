package com.mera.assistant;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;

public class MainActivity extends Activity {
    static final String[] NEED = {
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_CONTACTS,
            Manifest.permission.CALL_PHONE
    };

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        boolean missing = false;
        for (String permission : NEED) {
            if (checkSelfPermission(permission) != 0) missing = true;
        }
        if (missing) requestPermissions(NEED, 1);
        else go();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions, int[] results) {
        super.onRequestPermissionsResult(requestCode, permissions, results);
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == 0) go();
        else finish();
    }

    private void go() {
        startForegroundService(new Intent(this, ListenService.class));
        if (!Settings.System.canWrite(this)) {
            startActivity(new Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS,
                    Uri.parse("package:" + getPackageName())));
        }
        finish();
    }
}
