package com.knightlight.game;

import android.util.Log;
import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

public class SimpleLogger {
    private static final String TAG = "SimpleLogger";
    private static final String LOG_DIR = "logs";
    private static BufferedWriter writer = null;
    private static SimpleDateFormat dateFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault());

    public static void init(String basePath) {
        try {
            java.io.File logDir = new java.io.File(basePath, LOG_DIR);
            if (!logDir.exists() && !logDir.mkdirs()) { Log.w(TAG, "Failed to create log directory"); return; }
            String filename = "game_" + dateFormat.format(new Date()).replace(":", "_") + ".log";
            writer = new BufferedWriter(new FileWriter(new java.io.File(logDir, filename)));
            Log.d(TAG, "Logging initialized to: " + filename);
        } catch (IOException e) { Log.e(TAG, "Failed to initialize logger: " + e.getMessage()); }
    }

    public static void d(String tag, String message) { Log.d(tag, message); writeLog("DEBUG", tag, message); }
    public static void i(String tag, String message) { Log.i(tag, message); writeLog("INFO", tag, message); }
    public static void w(String tag, String message) { Log.w(tag, message); writeLog("WARN", tag, message); }
    public static void e(String tag, String message) { Log.e(tag, message); writeLog("ERROR", tag, message); }

    private static void writeLog(String level, String tag, String message) {
        if (writer == null) return;
        try {
            writer.write(dateFormat.format(new Date()) + " [" + level + "] " + tag + ": " + message);
            writer.newLine();
            writer.flush();
        } catch (IOException e) { Log.e(TAG, "Failed to write log: " + e.getMessage()); }
    }

    public static void close() {
        if (writer != null) {
            try { writer.close(); Log.d(TAG, "Logger closed"); }
            catch (IOException e) { Log.e(TAG, "Failed to close logger: " + e.getMessage()); }
            writer = null;
        }
    }
}
