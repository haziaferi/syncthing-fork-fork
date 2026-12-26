package com.nutomic.syncthingandroid.service;

import android.annotation.SuppressLint;
import android.app.PendingIntent;
import android.content.Intent;
import android.os.Build;
import android.service.quicksettings.Tile;
import android.service.quicksettings.TileService;

import com.nutomic.syncthingandroid.activities.PhotoShootActivity;

import androidx.annotation.RequiresApi;

@RequiresApi(api = Build.VERSION_CODES.N)
public class QuickSettingsTileCamera extends TileService {
    public QuickSettingsTileCamera() {
    }

    @Override
    public void onStartListening() {
        Tile tile = getQsTile();
        if (tile != null) {
            tile.setState(Tile.STATE_ACTIVE);
            tile.updateTile();
        }
        super.onStartListening();
    }

    @Override
    public void onClick() {
        // Fork: a locked phone unlocks first, as for the run state tile.
        if (isLocked()) {
            unlockAndRun(this::openCamera);
        } else {
            openCamera();
        }
        super.onClick();
    }

    /**
     * Fork: from Android 14 a tile may start an activity only through the panel and with a
     * PendingIntent; a plain start is blocked. Below that only the Intent overload exists.
     */
    @SuppressLint("StartActivityAndCollapseDeprecated")
    private void openCamera() {
        Intent intent = new Intent(getApplicationContext(), PhotoShootActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(PendingIntent.getActivity(this, 0, intent,
                    PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT));
        } else {
            startActivityAndCollapse(intent);
        }
    }
}
