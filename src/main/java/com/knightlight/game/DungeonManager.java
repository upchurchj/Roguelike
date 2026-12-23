package com.knightlight.game;

import java.util.*;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Thread-safe manager for dungeon progression and floor state.
 *
 * FIXED: getOrCreateLevel(floorNumber) built its level from currentFloor+1
 * regardless of the requested floor — caching a wrong-Difficulty level under
 * the requested key. Now builds from the requested floorNumber.
 */
public class DungeonManager {
    private final Map<Integer, DungeonLevel> levels;
    private final int maxFloor;
    private int currentFloor;
    private int floorsVisited = 0;
    private final ReadWriteLock lock = new ReentrantReadWriteLock();

    private DungeonManager(Builder builder) {
        this.levels = new TreeMap<>(builder.levels);
        this.maxFloor = builder.maxFloor;
        this.currentFloor = builder.startFloor;
    }

    public DungeonLevel getLevel(int floorNumber) {
        lock.readLock().lock();
        try {
            return levels.get(floorNumber);
        } finally {
            lock.readLock().unlock();
        }
    }

    public DungeonLevel getOrCreateLevel(int floorNumber) {
        lock.readLock().lock();
        try {
            if (levels.containsKey(floorNumber)) {
                return levels.get(floorNumber);
            }
        } finally {
            lock.readLock().unlock();
        }

        // FIXED: build the level for the REQUESTED floor, not currentFloor+1
        int safeFloor = Math.max(1, Math.min(floorNumber, GameBalance.MAX_DUNGEON_FLOOR));
        DungeonLevel newLevel = DungeonLevel.builder(safeFloor)
                .baseEnemyCount(5)
                .enemyDifficultyScaling(1.0f)
                .lootRarityThreshold(0.2f)
                .build();

        lock.writeLock().lock();
        try {
            if (!levels.containsKey(floorNumber)) {
                levels.put(floorNumber, newLevel);
            }
            return levels.get(floorNumber);
        } finally {
            lock.writeLock().unlock();
        }
    }

    public boolean progressFloor() {
        lock.writeLock().lock();
        try {
            if (currentFloor < maxFloor) {
                currentFloor++;
                floorsVisited++;
                return true;
            }
            return false;
        } finally {
            lock.writeLock().unlock();
        }
    }

    public boolean retreatFloor() {
        lock.writeLock().lock();
        try {
            if (currentFloor > 1) {
                currentFloor--;
                return true;
            }
            return false;
        } finally {
            lock.writeLock().unlock();
        }
    }

    public int getCurrentFloor() {
        lock.readLock().lock();
        try {
            return currentFloor;
        } finally {
            lock.readLock().unlock();
        }
    }

    public DungeonLevel getCurrentLevel() {
        return getOrCreateLevel(getCurrentFloor());
    }

    public boolean setCurrentFloor(int floorNumber) {
        lock.writeLock().lock();
        try {
            if (floorNumber >= 1 && floorNumber <= maxFloor) {
                currentFloor = floorNumber;
                return true;
            }
            return false;
        } finally {
            lock.writeLock().unlock();
        }
    }

    public boolean canProgress() {
        lock.readLock().lock();
        try {
            return currentFloor < maxFloor;
        } finally {
            lock.readLock().unlock();
        }
    }

    public int getMaxFloor() {
        return maxFloor;
    }

    public int getFloorsVisited() {
        return floorsVisited;
    }

    public Map<Integer, DungeonLevel> getAllLevels() {
        lock.readLock().lock();
        try {
            return new TreeMap<>(levels);
        } finally {
            lock.readLock().unlock();
        }
    }

    public void clearLevels() {
        lock.writeLock().lock();
        try {
            levels.clear();
        } finally {
            lock.writeLock().unlock();
        }
    }

    public static class Builder {
        private final Map<Integer, DungeonLevel> levels = new TreeMap<>();
        private int maxFloor = 99;
        private int startFloor = 1;

        public Builder() {}

        public Builder maxFloor(int maxFloor) {
            this.maxFloor = Math.max(1, Math.min(maxFloor, 99));
            return this;
        }

        public Builder startFloor(int startFloor) {
            this.startFloor = Math.max(1, Math.min(startFloor, this.maxFloor));
            return this;
        }

        public Builder addLevel(DungeonLevel level) {
            if (level != null) {
                levels.put(level.getFloorNumber(), level);
            }
            return this;
        }

        public Builder addLevels(Map<Integer, DungeonLevel> levelsMap) {
            if (levelsMap != null) {
                levels.putAll(levelsMap);
            }
            return this;
        }

        public DungeonManager build() {
            return new DungeonManager(this);
        }
    }

    public static Builder builder() {
        return new Builder();
    }

    @Override
    public String toString() {
        lock.readLock().lock();
        try {
            return String.format("DungeonManager{currentFloor=%d, maxFloor=%d, levelsLoaded=%d}",
                    currentFloor, maxFloor, levels.size());
        } finally {
            lock.readLock().unlock();
        }
    }
}
