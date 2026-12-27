package com.knightlight.game;

import android.util.Log;
import java.io.Serializable;

/**
 * Experience and level thresholds. Owned by exactly one Player instance.
 * Threshold: 30 * (level-1)^2  (quadratic; flat ~2.3 floors/level)
 */
public class ExperienceSystem implements Serializable {
    private static final long serialVersionUID = 1L;
    private static final String TAG = "ExperienceSystem";

    private int currentLevel;
    private long currentExperience;
    private long experienceForNextLevel;

    private static final long BASE_EXPERIENCE = 100L;
    private static final double EXP_MULTIPLIER = 1.5;

    public ExperienceSystem() {
        this.currentLevel = 1;
        this.currentExperience = 0;
        this.experienceForNextLevel = calculateExperienceThreshold(1);
    }

    private static long calculateExperienceThreshold(int level) {
        if (level < 1) {
            Log.w(TAG, "Invalid level requested: " + level);
            return 0L;
        }
        return Math.round(30.0 * (level - 1) * (level - 1));
    }

    /**
     * Add experience and level up as needed.
     * @param amount experience to add (negative amounts are ignored)
     * @return number of levels gained
     */
    public synchronized int addExperience(int amount) {
        if (amount < 0) {
            Log.w(TAG, "Negative experience amount ignored: " + amount);
            return 0;
        }

        currentExperience += amount;
        int levelsGained = 0;

while (currentExperience >= experienceForNextLevel) {
            currentExperience -= experienceForNextLevel;
            currentLevel++;
            experienceForNextLevel = calculateExperienceThreshold(currentLevel);
            levelsGained++;
            Log.d(TAG, "Level up! New level: " + currentLevel);
        }

        return levelsGained;
    }

    public synchronized int getCurrentLevel() { return currentLevel; }
    public synchronized long getCurrentExperience() { return currentExperience; }
    public synchronized long getExperienceForNextLevel() { return experienceForNextLevel; }

    public synchronized void setCurrentLevel(int level) {
        if (level < 1) level = 1;
        this.currentLevel = level;
        this.experienceForNextLevel = calculateExperienceThreshold(level);
    }

    public synchronized void setCurrentExperience(long experience) {
        if (experience < 0) experience = 0;
        this.currentExperience = experience;
    }
}
