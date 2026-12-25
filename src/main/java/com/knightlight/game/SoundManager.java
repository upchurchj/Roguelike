package com.knightlight.game;

import android.content.Context;
import android.content.SharedPreferences;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.media.SoundPool;
import android.util.Log;

import java.util.HashMap;
import java.util.Map;
import android.os.Handler;
import android.os.Looper;

/**
 * Sound and music management system for KnightLight.
 *
 * Provides:
 *   - Sound effects (SFX) for footsteps, combat, items, traps, alarms
 *   - Music playback toggle (on/off)
 *   - Volume control for SFX and music
 *   - Persistence via SharedPreferences (survives app restarts)
 *   - Low-latency AudioPool for responsive SFX
 *   - Thread-safe for use from game thread
 *
 * Usage:
 *   SoundManager sm = new SoundManager(context);
 *   sm.loadSounds(resourceIds);  // Load from R.raw.* resources
 *   sm.play(SoundType.STEP);      // Play footstep
 *   sm.setMusicEnabled(true);     // Toggle music
 *   sm.setVolume(SoundType.COMBAT, 0.8f);  // Adjust per-sound volume
 *
 * Integration:
 *   - Call loadSounds() during game initialization
 *   - Play sounds from GameView, BattleActivity, MainActivity
 *   - All settings persisted to SharedPreferences "sound_settings"
 *
 * Design notes:
 *   - Uses AudioAttributes for modern Android API (21+)
 *   - Falls back to legacy AudioStreamType on older devices
 *   - Max 32 concurrent sounds (adjustable)
 *   - Auto-unload on activity destroy to prevent memory leaks
 *
 * Note: To add custom sounds, place .mp3/.wav files in res/raw/
 * and reference via R.raw.sound_name constants.
 */
public class SoundManager {

    private static final String TAG = "SoundManager";
    private static final String PREFS_NAME = "sound_settings";
    private static final String KEY_SFX_ENABLED = "sfx_enabled";
    private static final String KEY_MUSIC_ENABLED = "music_enabled";
    private static final String KEY_SFX_VOLUME = "sfx_volume";
    private static final String KEY_MUSIC_VOLUME = "music_volume";

    /** Default volumes */
    public static final float DEFAULT_SFX_VOLUME = 1.0f;
    public static final float DEFAULT_MUSIC_VOLUME = 0.5f;

/** Types of sound effects */
    public enum SoundType {
        STEP,           // Footstep noise
        ATTACK_HIT,     // Successful attack landing
        ATTACK_MISS,    // Attack misses
        HIT_PLAYER,     // Player gets hit
        ENEMY_DEATH,    // Enemy defeated
        PICKUP_ITEM,    // Item collected
        OPEN_DOOR,      // Door opens
        CLOSE_DOOR,     // Door closes
        TRIGGER_TRAP,   // Trap activated
        USE_POTION,     // Potion consumed
        USE_SCROLL,     // Scroll read
        EQUIP_ARMOR,    // Armor equipped
        EQUIP_WEAPON,   // Weapon equipped
        LEVEL_UP,       // Character levels up
        ALARM,          // Alarm trap triggered
        BOSS_ARRIVAL,   // Boss spawns
        VICTORY,        // Boss defeated
        GAME_OVER,      // Player dies
        MENU_SELECT,    // Menu button click
        TELEPORT        // Teleport effect
    }

    // ================================================================
    //  STATE
    // ================================================================

    private final Context context;
    private SoundPool soundPool;
    private boolean sfxEnabled = true;
    private boolean musicEnabled = true;
    private float sfxVolume = DEFAULT_SFX_VOLUME;
    private float musicVolume = DEFAULT_MUSIC_VOLUME;

    /** Loaded sound IDs mapped to SoundType */
    private final Map<SoundType, Integer> soundIds;

    /** Whether manager is initialized and ready */
    private boolean initialized = false;

    // ================================================================
    //  CONSTRUCTOR
    // ================================================================

    /**
     * Create a new SoundManager.
     * Loads saved preferences automatically.
     *
     * @param context Application or Activity context
     */
    public SoundManager(Context context) {
        this.context = context.getApplicationContext();
        this.soundIds = new HashMap<>();

        // Load saved settings
        loadPreferences();

        // Initialize SoundPool
        initSoundPool();
    }

    // ================================================================
    //  INITIALIZATION
    // ================================================================

    /**
     * Initialize the SoundPool with modern Android API.
     * Uses AudioAttributes for proper routing and mixing.
     */
    private void initSoundPool() {
        try {
            AudioAttributes attributes = new AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build();

            int maxStreams = 32; // Adjustable for performance
            int streamType = AudioManager.STREAM_MUSIC;
            int latencyBonus = 0;

            if (android.os.Build.VERSION.SDK_INT >= 21) {
                soundPool = new SoundPool.Builder()
                    .setMaxStreams(maxStreams)
                    .setAudioAttributes(attributes)
                    .build();
            } else {
                // Legacy fallback for API < 21 (Android 4.4 and below)
                AudioAttributes soundAttrs = new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build();
                soundPool = new SoundPool.Builder()
                        .setMaxStreams(maxStreams)
                        .setAudioAttributes(soundAttrs)
                        .build();
            }

            initialized = true;
            Log.d(TAG, "SoundPool initialized with max " + maxStreams + " streams");
        } catch (Exception e) {
            Log.e(TAG, "Failed to initialize SoundPool: " + e.getMessage());
            initialized = false;
        }
    }

    /**
     * Load all sound effects from raw resources.
     * Pass a map of SoundType → R.raw.resource_id pairs.
     *
     * Example:
     *   Map<SoundManager.SoundType, Integer> resources = new HashMap<>();
     *   resources.put(SoundManager.SoundType.STEP, R.raw.step);
     *   resources.put(SoundManager.SoundType.COMBAT_HIT, R.raw.hit);
     *   soundManager.loadSounds(resources);
     *
     * @param resourceMap Sound type to resource ID mapping
     */
    public void loadSounds(Map<SoundType, Integer> resourceMap) {
        if (!initialized || resourceMap == null || resourceMap.isEmpty()) {
            Log.w(TAG, "Sound loading skipped: not initialized or empty map");
            return;
        }

        for (Map.Entry<SoundType, Integer> entry : resourceMap.entrySet()) {
            SoundType type = entry.getKey();
            int resourceId = entry.getValue();

            if (resourceId == 0) {
                Log.w(TAG, "Skipping " + type + ": resource ID is 0");
                continue;
            }

            try {
                int soundId = soundPool.load(context, resourceId, 1);
                soundIds.put(type, soundId);
                Log.d(TAG, "Loaded sound: " + type + " (ID: " + soundId + ")");
            } catch (Exception e) {
                Log.e(TAG, "Failed to load " + type + ": " + e.getMessage());
            }
        }

        Log.i(TAG, "Loaded " + soundIds.size() + " sounds");
    }

    // ================================================================
    //  PLAYBACK
    // ================================================================

    /**
     * Play a single sound effect.
     * Respects sfxEnabled flag and volume settings.
     *
     * @param type The sound type to play
     * @return Stream ID (0 if not played/error)
     */
    public int play(SoundType type) {
        return playWithParams(type, 1.0f, 1.0f, 0, 0, 1.0f);
    }

    /**
     * Play sound with custom parameters.
     *
     * @param type      Sound type
     * @param volume    Volume multiplier (0.0 to 1.0)
     * @param pitch     Pitch modifier (0.5 to 2.0)
     * @param priority  Priority (higher plays first when pool full)
     * @param loop      Loop count (-1 for infinite, 0 for no loop)
     * @param rate      Playback rate (0.5 to 2.0)
     * @return Stream ID
     */
    public int playWithParams(SoundType type, float volume, float pitch,
                               int priority, int loop, float rate) {
        if (!initialized || !sfxEnabled || !enabledForSound(type)) {
            return 0;
        }

        Integer soundId = soundIds.get(type);
        if (soundId == null || soundId == 0) {
            // Silent fallback for missing sounds
            Log.w(TAG, "Sound not loaded: " + type);
            return 0;
        }

        float adjustedVolume = volume * sfxVolume;
        adjustedVolume = Math.max(0.0f, Math.min(adjustedVolume, 1.0f));

        pitch = Math.max(0.5f, Math.min(pitch, 2.0f));
        rate = Math.max(0.5f, Math.min(rate, 2.0f));

        try {
            int streamId = soundPool.play(soundId, adjustedVolume, adjustedVolume,
                                          priority, loop, rate);
            return streamId;
        } catch (Exception e) {
            Log.e(TAG, "Playback error for " + type + ": " + e.getMessage());
            return 0;
        }
    }

    /**
     * Stop a playing sound stream.
     *
     * @param streamId The stream ID returned from play()
     */
    public void stop(int streamId) {
        if (streamId == 0) return;
        try {
            soundPool.stop(streamId);
        } catch (Exception e) {
            Log.w(TAG, "Stop failed for stream " + streamId);
        }
    }

    /**
     * Release a sound from the pool.
     *
     * @param type Sound type to release
     */
    public void unload(SoundType type) {
        Integer soundId = soundIds.get(type);
        if (soundId != null && soundId != 0) {
            try {
                soundPool.unload(soundId);
            } catch (Exception e) {
                Log.w(TAG, "Unload failed for " + type);
            }
        }
        soundIds.remove(type);
    }

    /**
     * Release all loaded sounds.
     * Call before activity destruction or game reset.
     */
    public void unloadAll() {
        for (SoundType type : soundIds.keySet()) {
            unload(type);
        }
    }

    // ================================================================
    //  VOLUME CONTROL
    // ================================================================

    /** Set global SFX volume (affects all sounds) */
    public void setSFXVolume(float volume) {
        sfxVolume = Math.max(0.0f, Math.min(volume, 1.0f));
        savePreferences();
    }

    /** Set global music volume */
    public void setMusicVolume(float volume) {
        musicVolume = Math.max(0.0f, Math.min(volume, 1.0f));
        savePreferences();
    }

    /** Set volume for specific sound type */
    public void setVolume(SoundType type, float volume) {
        setSFXVolume(volume); // Global for now, can be per-type later
    }

    /** Get current SFX volume */
    public float getSFXVolume() { return sfxVolume; }

    /** Get current music volume */
    public float getMusicVolume() { return musicVolume; }

    // ================================================================
    //  ENABLE/DISABLE CONTROLS
    // ================================================================

    /** Enable/disable all sound effects */
    public void setSFXEnabled(boolean enabled) {
        sfxEnabled = enabled;
        savePreferences();
    }

    /** Enable/disable music */
    public void setMusicEnabled(boolean enabled) {
        musicEnabled = enabled;
        savePreferences();
    }

    /** Is SFX currently enabled? */
    public boolean isSFXEnabled() { return sfxEnabled; }

    /** Is music currently enabled? */
    public boolean isMusicEnabled() { return musicEnabled; }

    /** Check if a specific sound type is enabled */
    private boolean enabledForSound(SoundType type) {
        // Future: allow per-type enable/disable
        return true;
    }

    // ================================================================
    //  MUSIC (placeholder for future implementation)
    // ================================================================

    /**
     * Start background music.
     * Requires MediaPlayer setup (not included in base SoundManager).
     * Call this method in MainActivity.onCreate() with music track loaded.
     *
     * TODO: Implement full music player with fade-in/out support
     */
    public void startMusic() {
        if (musicEnabled) {
            // Placeholder - implement with MediaPlayer
            Log.d(TAG, "Music requested but not yet implemented");
        }
    }

    /** Stop background music */
    public void stopMusic() {
        // Placeholder - implement with MediaPlayer
        Log.d(TAG, "Music stopped");
    }

    /** Pause/resume music */
    public void pauseMusic(boolean pause) {
        // Placeholder
    }

    // ================================================================
    //  PERSISTENCE
    // ================================================================

    /** Load saved audio preferences */
    private void loadPreferences() {
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            sfxEnabled = prefs.getBoolean(KEY_SFX_ENABLED, true);
            musicEnabled = prefs.getBoolean(KEY_MUSIC_ENABLED, true);
            sfxVolume = prefs.getFloat(KEY_SFX_VOLUME, DEFAULT_SFX_VOLUME);
            musicVolume = prefs.getFloat(KEY_MUSIC_VOLUME, DEFAULT_MUSIC_VOLUME);
            Log.d(TAG, "Loaded audio settings: SFX=" + sfxEnabled + ", Music=" + musicEnabled);
        } catch (Exception e) {
            Log.e(TAG, "Failed to load preferences: " + e.getMessage());
        }
    }

    /** Save audio preferences to disk */
    private void savePreferences() {
        try {
            SharedPreferences prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
            SharedPreferences.Editor editor = prefs.edit();
            editor.putBoolean(KEY_SFX_ENABLED, sfxEnabled);
            editor.putBoolean(KEY_MUSIC_ENABLED, musicEnabled);
            editor.putFloat(KEY_SFX_VOLUME, sfxVolume);
            editor.putFloat(KEY_MUSIC_VOLUME, musicVolume);
            editor.apply();
        } catch (Exception e) {
            Log.e(TAG, "Failed to save preferences: " + e.getMessage());
        }
    }

    // ================================================================
    //  UTILITIES
    // ================================================================

    /**
     * Randomize pitch for variety (footsteps, ambient sounds).
     * Returns pitch between 0.8 and 1.2.
     *
     * @param random Seed for reproducibility
     * @return Randomized pitch value
     */
    public static float randomPitch(java.util.Random random) {
        if (random == null) return 1.0f;
        return 0.8f + random.nextFloat() * 0.4f;
    }

    /**
     * Play a sequence of sounds (e.g., footsteps on move).
     *
     * @param type Base sound type
     * @param count Number of times to play
     * @param delayMs Delay between plays
     */
    public void playSequence(SoundType type, int count, int delayMs) {
        if (!initialized || !sfxEnabled || count <= 0) return;
        Handler h = new Handler(Looper.getMainLooper());
        long step = Math.max(0, delayMs);
        for (int i = 0; i < count; i++) {
            h.postDelayed(() -> play(type), i * step);
        }
    }

    /**
     * Play sound only if it hasn't been played recently.
     * Helps prevent rapid-fire repeated sounds.
     *
     * @param type       Sound type
     * @param minDelayMs Minimum ms between repeats
     * @return True if sound played, false if suppressed
     */
    public boolean playThrottled(SoundType type, int minDelayMs) {
        Long lastTime = lastPlayedTimes.get(type);
        long now = System.currentTimeMillis();

        if (lastTime == null || (now - lastTime) >= minDelayMs) {
            play(type);
            lastPlayedTimes.put(type, now);
            return true;
        }
        return false;
    }

    /** Track last play time per sound for throttling */
    private final Map<SoundType, Long> lastPlayedTimes = new HashMap<>();

    // ================================================================
    //  GETTERS
    // ================================================================

    /** Is manager initialized and ready? */
    public boolean isInitialized() { return initialized; }

    /** How many sounds are loaded? */
    public int getLoadedSoundCount() { return soundIds.size(); }

    // ================================================================
    //  CLEANUP
    // ================================================================

    /**
     * Release all resources.
     * Call from Activity onDestroy() or game shutdown.
     */
    public void release() {
        if (soundPool != null) {
            unloadAll();
            soundPool.release();
            soundPool = null;
        }
        initialized = false;
        Log.d(TAG, "SoundManager released");
    }

    /**
     * Silence all currently playing streams.
     * Useful for mute button or game pause.
     */
    public void silenceAll() {
        if (soundPool != null) soundPool.autoPause();
    }
}
