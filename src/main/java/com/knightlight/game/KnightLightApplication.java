package com.knightlight.game;

import android.app.Application;
import android.util.Log;
import android.content.Context;

/**
 * Custom Application class to ensure crash handler initializes early.
 * Fixes silent install failures caused by late/unavailable crash handling.
 * 
 * Registration required in AndroidManifest.xml:
 * <application android:name=".KnightLightApplication" ...>
 */
public class KnightLightApplication extends Application {
    private static final String TAG = "KnightLightApp";
    private static KnightLightApplication instance;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        
        Log.d(TAG, "=== Application onCreate() called ===");
        Log.d(TAG, "Package: " + getPackageName());
        Log.d(TAG, "SDK Version: " + android.os.Build.VERSION.SDK_INT);
        
        // CRITICAL: Install crash handler BEFORE any other initialization
        try {
            CrashHandler crashHandler = new CrashHandler(getApplicationContext());
            Thread.setDefaultUncaughtExceptionHandler(crashHandler);
            Log.d(TAG, "✅ CrashHandler installed successfully");
        } catch (Exception e) {
            Log.e(TAG, "❌ Failed to install CrashHandler: " + e.getMessage(), e);
        }
        
        // Verify LootTable singleton (early validation)
        try {
            LootTable lt = LootTable.getInstance();
            if (lt != null) {
                Log.d(TAG, "✅ LootTable singleton verified");
            } else {
                Log.e(TAG, "❌ LootTable.getInstance() returned null!");
            }
        } catch (Exception e) {
            Log.e(TAG, "❌ LootTable verification failed: " + e.getMessage(), e);
        }
    }

    public static KnightLightApplication getInstance() {
        return instance;
    }

    @Override
    public void onTerminate() {
        super.onTerminate();
        instance = null;
        Log.d(TAG, "Application terminated");
    }
}
