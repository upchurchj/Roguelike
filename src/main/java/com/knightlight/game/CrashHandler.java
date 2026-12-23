package com.knightlight.game;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Log;
import java.io.BufferedOutputStream;
import java.io.BufferedWriter;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class CrashHandler implements Thread.UncaughtExceptionHandler {
    private static final String TAG = "CrashHandler";
    private static final String EMERGENCY_SAVE = "emergency_save.dat";

    private static volatile Runnable emergencySaveHook;

    /** Registered by MainActivity; runs the same path as autosave. */
    public static void setEmergencySaveHook(Runnable hook) {
        emergencySaveHook = hook;
    }

    // FIX: Mark as transient to prevent accidental serialization
    private final transient Context context;
    private final transient Thread.UncaughtExceptionHandler defaultHandler;

    public CrashHandler(Context context) {
        this.context = context.getApplicationContext();
        this.defaultHandler = Thread.getDefaultUncaughtExceptionHandler();
        Log.d(TAG, "CrashHandler installed with app context");
    }

    @Override
    public void uncaughtException(Thread thread, Throwable throwable) {
        Log.e(TAG, "UNCAUGHT EXCEPTION on thread " + thread.getName(), throwable);

        try {
            logCrashDetails(throwable);
            // FIX: Wrap emergency save in its own try-catch to prevent recursive crash
            try {
                emergencySave();
            } catch (Exception e) {
                Log.e(TAG, "Emergency save failed but continuing...", e);
            }
            writeCrashDump(throwable);
            setRecoveryFlag(true);
        } catch (Exception e) {
            Log.e(TAG, "Critical error in crash handler itself!", e);
        }

        if (defaultHandler != null) {
            defaultHandler.uncaughtException(thread, throwable);
        } else {
            Log.w(TAG, "No default handler, forcing process termination");
            android.os.Process.killProcess(android.os.Process.myPid());
            System.exit(10);
        }
    }

    private void logCrashDetails(Throwable throwable) {
        StackTraceElement[] stack = throwable.getStackTrace();
        StringBuilder sb = new StringBuilder();
        sb.append("=== CRASH REPORT ===\n");
        sb.append("Time: ").append(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(new Date())).append("\n");
        sb.append("Thread: ").append(Thread.currentThread().getName()).append("\n");
        sb.append("Device: ").append(android.os.Build.MODEL).append(" (Android ").append(android.os.Build.VERSION.RELEASE).append(", API ").append(android.os.Build.VERSION.SDK_INT).append(")\n");
        sb.append("Package: ").append(context.getPackageName()).append("\n");
        sb.append("Exception: ").append(throwable.getClass().getName()).append(": ").append(throwable.getMessage()).append("\n\n");
        sb.append("Stack Trace:\n");
        for (StackTraceElement elem : stack) sb.append("  at ").append(elem.toString()).append("\n");
        sb.append("==================\n");
        Log.w(TAG, sb.toString());
    }

    private void writeCrashDump(Throwable throwable) {
        // FIX: Add null safety for context
        if (context == null) {
            Log.e(TAG, "Cannot write crash dump: context is null");
            return;
        }
        
        File crashDir = new File(context.getFilesDir(), "crashes");
        if (!crashDir.exists()) {
            if (!crashDir.mkdirs()) {
                Log.e(TAG, "Cannot create crash directory!");
                return;
            }
        }

        String timestamp = new SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(new Date());
        File crashFile = new File(crashDir, "crash_" + timestamp + ".txt");

        PrintWriter pw = null;
        try {
            pw = new PrintWriter(new BufferedWriter(new FileWriter(crashFile)));
            pw.println("Crash Time: " + timestamp);
            pw.println("Device: " + android.os.Build.MODEL + " (API " + android.os.Build.VERSION.SDK_INT + ")");
            pw.println("Package: " + context.getPackageName());
            pw.println("Free Storage: " + getFreeStorage() + " MB");
            pw.println("Memory Info: " + getMemoryInfo());
            pw.println();
            pw.println("STACK TRACE:");
            throwable.printStackTrace(pw);
            pw.flush();
            Log.d(TAG, "Crash dump written to: " + crashFile.getAbsolutePath());
        } catch (Exception e) {
            Log.e(TAG, "Failed to write crash dump: " + e.getMessage(), e);
        } finally {
            if (pw != null) pw.close();
        }
        pruneCrashDumps(crashDir);
    }

    /** Keep the newest 20 crash dumps; deletes the rest. */
    private void pruneCrashDumps(File crashDir) {
        File[] old = crashDir.listFiles((d, n) -> n.startsWith("crash_") && n.endsWith(".txt"));
        if (old == null || old.length <= 20) return;
        java.util.Arrays.sort(old, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
        for (int i = 0; i < old.length - 20; i++) old[i].delete();
    }

    private long getFreeStorage() {
        if (context == null) return -1;
        try {
            File path = context.getExternalFilesDir(null);
            if (path == null) return -1;
            android.os.StatFs stat = new android.os.StatFs(path.getPath());
            return stat.getAvailableBytes() / (1024 * 1024);
        } catch (Exception e) {
            return -1;
        }
    }

    private String getMemoryInfo() {
        if (context == null) return "Unknown";
        android.app.ActivityManager.MemoryInfo memInfo = new android.app.ActivityManager.MemoryInfo();
        android.app.ActivityManager activityManager = (android.app.ActivityManager) context.getSystemService(Context.ACTIVITY_SERVICE);
        if (activityManager != null) {
            activityManager.getMemoryInfo(memInfo);
            return String.format("Avail Mem: %.1fGB, Threshold: %dMB",
                memInfo.availMem / (1024.0 * 1024.0 * 1024.0), memInfo.threshold);
        }
        return "Unknown";
    }

    /**
     * FIX: Added comprehensive null-safety guards throughout emergency save
     * Prevents NPE crashes during early startup before context/filesDir are ready
     */
    private void emergencySave() {
        Runnable hook = emergencySaveHook;
        if (hook == null) {
            Log.w(TAG, "No emergency-save hook registered");
            return;
        }
        try {
            hook.run();
            Log.d(TAG, "Emergency save completed");
        } catch (Exception e) {
            Log.e(TAG, "Emergency save failed: " + e.getMessage(), e);
        }
    }


    private void setRecoveryFlag(boolean recoveryNeeded) {
        if (context == null) {
            Log.e(TAG, "Cannot set recovery flag: context is null");
            return;
        }
        SharedPreferences prefs = context.getSharedPreferences("game_state", Context.MODE_PRIVATE);
        SharedPreferences.Editor editor = prefs.edit();
        editor.putBoolean("recovery_needed", recoveryNeeded).commit();
        Log.d(TAG, "Recovery flag set to: " + recoveryNeeded);
    }

    public boolean needsRecovery() {
        if (context == null) return false;
        SharedPreferences prefs = context.getSharedPreferences("game_state", Context.MODE_PRIVATE);
        return prefs.getBoolean("recovery_needed", false);
    }

    public void clearRecoveryFlag() {
        if (context == null) {
            Log.e(TAG, "Cannot clear recovery flag: context is null");
            return;
        }
        SharedPreferences prefs = context.getSharedPreferences("game_state", Context.MODE_PRIVATE);
        prefs.edit().remove("recovery_needed").apply();
        Log.d(TAG, "Recovery flag cleared");
    }
}
