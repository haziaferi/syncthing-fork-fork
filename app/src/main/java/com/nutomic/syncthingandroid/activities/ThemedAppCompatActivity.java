package com.nutomic.syncthingandroid.activities;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AppCompatDelegate;
import androidx.core.view.WindowCompat;
import androidx.preference.PreferenceManager;

import com.nutomic.syncthingandroid.backup.ui.RestoreOutcome;

/**
 * Provides a themed instance of AppCompatActivity.
 */
public abstract class ThemedAppCompatActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        // Load theme. Fork: a restored configuration can hold anything here, of any type.
        AppCompatDelegate.setDefaultNightMode(
                RestoreOutcome.themeMode(PreferenceManager.getDefaultSharedPreferences(this)));
        super.onCreate(savedInstanceState);

        // Opt-in to edge-to-edge. Fork: only now, because on Android 14 and older this builds the
        // window, which reads the status bar and the background from the theme once. Before
        // super.onCreate the first screen of a process still has the phone's light or dark mode.
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
    }
}
