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
        // Opt-in to edge-to-edge
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);

        // Load theme. Fork: a restored configuration can hold anything here, of any type.
        AppCompatDelegate.setDefaultNightMode(
                RestoreOutcome.themeMode(PreferenceManager.getDefaultSharedPreferences(this)));
        super.onCreate(savedInstanceState);
    }
}
