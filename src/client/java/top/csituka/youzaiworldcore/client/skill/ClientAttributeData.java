package top.csituka.youzaiworldcore.client.skill;

import top.csituka.youzaiworldcore.network.AttributeSyncPayload;

public class ClientAttributeData {

    private static long skillPointsAvailable;
    private static int maxHealth;
    private static int healingAmplification;
    private static int miningSpeed;
    private static int movementSpeed;
    private static int luck;
    private static int jumpAmplitude;
    private static int oxygenConsumption;
    private static int satietyConsumption;
    private static long playerLevel = 1;

    public static void update(AttributeSyncPayload p) {
        skillPointsAvailable = p.skillPointsAvailable();
        maxHealth = p.maxHealth();
        healingAmplification = p.healingAmplification();
        miningSpeed = p.miningSpeed();
        movementSpeed = p.movementSpeed();
        luck = p.luck();
        jumpAmplitude = p.jumpAmplitude();
        oxygenConsumption = p.oxygenConsumption();
        satietyConsumption = p.satietyConsumption();
        playerLevel = p.playerLevel();
    }

    public static long getSkillPointsAvailable() { return skillPointsAvailable; }
    public static int getMaxHealth() { return maxHealth; }
    public static int getHealingAmplification() { return healingAmplification; }
    public static int getMiningSpeed() { return miningSpeed; }
    public static int getMovementSpeed() { return movementSpeed; }
    public static int getLuck() { return luck; }
    public static int getJumpAmplitude() { return jumpAmplitude; }
    public static int getOxygenConsumption() { return oxygenConsumption; }
    public static int getSatietyConsumption() { return satietyConsumption; }
    public static long getPlayerLevel() { return playerLevel; }

    public static int get(String key) {
        return switch (key) {
            case "maxHealth" -> maxHealth;
            case "healingAmplification" -> healingAmplification;
            case "miningSpeed" -> miningSpeed;
            case "movementSpeed" -> movementSpeed;
            case "luck" -> luck;
            case "jumpAmplitude" -> jumpAmplitude;
            case "oxygenConsumption" -> oxygenConsumption;
            case "satietyConsumption" -> satietyConsumption;
            default -> 0;
        };
    }
}
