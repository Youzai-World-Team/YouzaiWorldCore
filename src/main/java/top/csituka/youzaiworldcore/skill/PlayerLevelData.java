package top.csituka.youzaiworldcore.skill;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.util.UUID;

@SuppressWarnings("null")
public class PlayerLevelData {

    public static final Gson GSON = new GsonBuilder()
            .setPrettyPrinting()
            .create();

    public UUID uuid;
    public String username;
    public long totalExp;
    public long level;

    public PlayerLevelData() {
        this.level = 1;
    }

    public PlayerLevelData(UUID uuid, String username) {
        this.uuid = uuid;
        this.username = username;
        this.totalExp = 0;
        this.level = 1;
    }

    public void normalize() {
        totalExp = AdventureLevelManager.clampUnsigned(totalExp);
        if (level <= 0) {
            level = AdventureLevelManager.getLevelFromExp(totalExp);
        } else {
            level = AdventureLevelManager.clampLevel(level);
        }
    }

    public void addExp(long amount) {
        if (amount <= 0) return;
        normalize();
        totalExp = saturatedAdd(totalExp, amount);
        long derived = AdventureLevelManager.getLevelFromExp(totalExp);
        if (derived > level) level = derived;
    }

    public void addLevel(long amount) {
        if (amount <= 0) return;
        normalize();
        long oldLevel = level;
        level = saturatedAddLevel(level, amount);
        if (level == oldLevel) return;
        long oldBase = AdventureLevelManager.totalExpForLevel(oldLevel);
        long newBase = AdventureLevelManager.totalExpForLevel(level);
        if (newBase >= AdventureLevelManager.UNSIGNED_INT_MAX) {
            totalExp = AdventureLevelManager.UNSIGNED_INT_MAX;
        } else if (totalExp < oldBase) {
            totalExp = newBase;
        } else {
            totalExp = saturatedAdd(totalExp, newBase - oldBase);
        }
    }

    public void setExp(long value) {
        totalExp = AdventureLevelManager.clampUnsigned(value);
        level = AdventureLevelManager.getLevelFromExp(totalExp);
    }

    public void setLevel(long value) {
        level = AdventureLevelManager.clampLevel(value);
        totalExp = AdventureLevelManager.totalExpForLevel(level);
    }

    public void reset() {
        totalExp = 0;
        level = 1;
    }

    private static long saturatedAdd(long a, long b) {
        if (b <= 0) return a;
        long max = AdventureLevelManager.UNSIGNED_INT_MAX;
        if (a >= max - b) return max;
        return a + b;
    }

    private static long saturatedAddLevel(long a, long b) {
        long max = AdventureLevelManager.UNSIGNED_INT_MAX;
        if (a >= max - b) return max;
        return a + b;
    }

    public long getLevel() {
        if (level <= 0) normalize();
        return level;
    }

    public long getCurrentLevelExp() {
        normalize();
        return AdventureLevelManager.getCurrentLevelExp(totalExp, level);
    }

    public long getExpForNextLevel() {
        return AdventureLevelManager.expForNextLevel(getLevel());
    }
}
