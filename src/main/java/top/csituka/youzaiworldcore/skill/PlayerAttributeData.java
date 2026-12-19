package top.csituka.youzaiworldcore.skill;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;

import java.util.UUID;

@SuppressWarnings("null")
public class PlayerAttributeData {

    public static final Gson GSON = new GsonBuilder()
            .setPrettyPrinting()
            .create();

    public static final int MAX_ATTRIBUTE_POINTS = 20;

    public static final String[] ATTRIBUTE_KEYS = {
            "maxHealth", "healingAmplification", "miningSpeed", "movementSpeed",
            "luck", "jumpAmplitude", "oxygenConsumption", "satietyConsumption"
    };

    public UUID uuid;
    public String username;
    public long skillPointsAvailable;

    public int maxHealth;
    public int healingAmplification;
    public int miningSpeed;
    public int movementSpeed;
    public int luck;
    public int jumpAmplitude;
    public int oxygenConsumption;
    public int satietyConsumption;

    public PlayerAttributeData() {
    }

    public PlayerAttributeData(UUID uuid, String username) {
        this.uuid = uuid;
        this.username = username;
    }

    public void normalize() {
        skillPointsAvailable = AdventureLevelManager.clampUnsigned(skillPointsAvailable);
        for (String key : ATTRIBUTE_KEYS) {
            int value = get(key);
            if (value < 0 || value > MAX_ATTRIBUTE_POINTS) {
                set(key, Math.clamp(value, 0, MAX_ATTRIBUTE_POINTS));
            }
        }
    }

    public static boolean isValidKey(String key) {
        if (key == null) return false;
        for (String candidate : ATTRIBUTE_KEYS) {
            if (candidate.equals(key)) return true;
        }
        return false;
    }

    public int get(String key) {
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

    public void set(String key, int value) {
        switch (key) {
            case "maxHealth" -> maxHealth = value;
            case "healingAmplification" -> healingAmplification = value;
            case "miningSpeed" -> miningSpeed = value;
            case "movementSpeed" -> movementSpeed = value;
            case "luck" -> luck = value;
            case "jumpAmplitude" -> jumpAmplitude = value;
            case "oxygenConsumption" -> oxygenConsumption = value;
            case "satietyConsumption" -> satietyConsumption = value;
            default -> { }
        }
    }

    public void clearAttributes() {
        for (String key : ATTRIBUTE_KEYS) {
            set(key, 0);
        }
    }
}
