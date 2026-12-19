package top.csituka.youzaiworldcore.skill;

import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import top.csituka.youzaiworldcore.YouzaiworldCore;
import top.csituka.youzaiworldcore.network.AttributeSyncPayload;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

@SuppressWarnings("null")
public class AttributeManager {

    private static final String MODIFIER_NS = "youzaiworldcore_attr_";
    private static final Map<UUID, Double> OXYGEN_ACCUMULATORS = new ConcurrentHashMap<>();

    public static void initialize() {
        DebugLogger.SERVER.entering("AttributeManager", "initialize");

        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            server.execute(() -> {
                ServerPlayer player = handler.getPlayer();
                applyAllAttributes(player);
                syncToClient(player);
            });
        });
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                OXYGEN_ACCUMULATORS.remove(handler.getPlayer().getUUID()));

        DebugLogger.SERVER.exiting("AttributeManager", "initialize");
    }

    public static boolean handleUpgrade(ServerPlayer player, String attributeKey) {
        if (!PlayerAttributeData.isValidKey(attributeKey)) return false;
        UUID uuid = player.getUUID();
        PlayerAttributeData data = PlayerAttributeStorage.getOrCreate(uuid, player.getName().getString());
        if (data.skillPointsAvailable <= 0) return false;
        int current = data.get(attributeKey);
        if (current >= PlayerAttributeData.MAX_ATTRIBUTE_POINTS) return false;

        data.set(attributeKey, current + 1);
        data.skillPointsAvailable--;
        PlayerAttributeStorage.markDirty(uuid);

        applySingleAttribute(player, attributeKey, current + 1);
        syncToClient(player);
        DebugLogger.SERVER.info("AttributeManager", "玩家 {} 属性 {}: {} → {} (剩余属性点 {})",
                player.getName().getString(), attributeKey, current, current + 1, data.skillPointsAvailable);
        return true;
    }

    public static boolean handleDowngrade(ServerPlayer player, String attributeKey) {
        if (!PlayerAttributeData.isValidKey(attributeKey)) return false;
        UUID uuid = player.getUUID();
        PlayerAttributeData data = PlayerAttributeStorage.getOrCreate(uuid, player.getName().getString());
        int current = data.get(attributeKey);
        if (current <= 0) return false;

        data.set(attributeKey, current - 1);
        if (data.skillPointsAvailable < AdventureLevelManager.UNSIGNED_INT_MAX) {
            data.skillPointsAvailable++;
        }
        PlayerAttributeStorage.markDirty(uuid);

        applySingleAttribute(player, attributeKey, current - 1);
        syncToClient(player);
        DebugLogger.SERVER.info("AttributeManager", "玩家 {} 降低属性 {}: {} → {} (剩余属性点 {})",
                player.getName().getString(), attributeKey, current, current - 1, data.skillPointsAvailable);
        return true;
    }

    public static void applyAllAttributes(ServerPlayer player) {
        UUID uuid = player.getUUID();
        PlayerAttributeData data = PlayerAttributeStorage.get(uuid);
        if (data == null) return;

        removeLegacyModifiers(player);
        for (String key : PlayerAttributeData.ATTRIBUTE_KEYS) {
            applySingleAttribute(player, key, data.get(key));
        }
    }

    public static void applySingleAttribute(ServerPlayer player, String key, int points) {
        String suffix = modifierSuffix(key);
        if (suffix == null) return;

        double oldMax = player.getMaxHealth();
        float oldHealth = player.getHealth();

        switch (key) {
            case "maxHealth" -> applyModifier(player, Attributes.MAX_HEALTH, suffix,
                    points * 1.0, AttributeModifier.Operation.ADD_VALUE);
            case "miningSpeed" -> applyModifier(player, Attributes.BLOCK_BREAK_SPEED, suffix,
                    points * 0.01, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
            case "movementSpeed" -> applyModifier(player, Attributes.MOVEMENT_SPEED, suffix,
                    points * 0.01, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
            case "jumpAmplitude" -> applyModifier(player, Attributes.JUMP_STRENGTH, suffix,
                    points * 0.01, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
            case "luck" -> applyModifier(player, Attributes.LUCK, suffix,
                    points * 1.0, AttributeModifier.Operation.ADD_VALUE);
            default -> {
            }
        }

        if ("maxHealth".equals(key)) {
            double newMax = player.getMaxHealth();
            if (oldHealth > 0 && oldMax > 0 && newMax != oldMax) {
                double scaled = oldHealth * (newMax / oldMax);
                player.setHealth((float) Math.min(newMax, Math.max(0.0, scaled)));
            }
        }
    }

    private static String modifierSuffix(String key) {
        return switch (key) {
            case "maxHealth" -> "max_health";
            case "miningSpeed" -> "mining_speed";
            case "movementSpeed" -> "movement_speed";
            case "jumpAmplitude" -> "jump_strength";
            case "luck" -> "luck";
            default -> null;
        };
    }

    private static void applyModifier(ServerPlayer player, Holder<Attribute> attribute,
                                       String suffix, double amount, AttributeModifier.Operation operation) {
        Identifier id = Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, MODIFIER_NS + suffix);
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;

        instance.removeModifier(id);
        if (amount != 0) {
            instance.addPermanentModifier(new AttributeModifier(id, amount, operation));
        }
    }

    private static void removeLegacyModifiers(ServerPlayer player) {
        removeFrom(player, Attributes.ATTACK_DAMAGE, Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, MODIFIER_NS + "melee_damage"));
        removeFrom(player, Attributes.ATTACK_DAMAGE, Identifier.fromNamespaceAndPath(YouzaiworldCore.MOD_ID, MODIFIER_NS + "ranged_damage"));
    }

    private static void removeFrom(ServerPlayer player, Holder<Attribute> attribute, Identifier id) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance != null) instance.removeModifier(id);
    }

    public static void syncToClient(ServerPlayer player) {
        UUID uuid = player.getUUID();
        PlayerAttributeData data = PlayerAttributeStorage.getOrCreate(uuid, player.getName().getString());
        long playerLevel = PlayerLevelStorage.getOrCreate(uuid, player.getName().getString()).getLevel();

        ServerPlayNetworking.send(player, new AttributeSyncPayload(
                data.skillPointsAvailable,
                data.maxHealth,
                data.healingAmplification,
                data.miningSpeed,
                data.movementSpeed,
                data.luck,
                data.jumpAmplitude,
                data.oxygenConsumption,
                data.satietyConsumption,
                playerLevel
        ));
    }

    public static void grantSkillPoint(UUID uuid, String username) {
        grantSkillPoints(uuid, username, 1);
    }

    public static void grantSkillPoints(UUID uuid, String username, long amount) {
        if (amount <= 0) return;
        PlayerAttributeData data = PlayerAttributeStorage.getOrCreate(uuid, username);
        data.skillPointsAvailable = saturatedAdd(data.skillPointsAvailable, amount);
        PlayerAttributeStorage.markDirty(uuid);
    }

    public static void addPoints(ServerPlayer player, long amount) {
        if (player == null || amount <= 0) return;
        UUID uuid = player.getUUID();
        PlayerAttributeData data = PlayerAttributeStorage.getOrCreate(uuid, player.getName().getString());
        data.skillPointsAvailable = saturatedAdd(data.skillPointsAvailable, amount);
        PlayerAttributeStorage.markDirty(uuid);
        syncToClient(player);
    }

    public static void setPoints(ServerPlayer player, long value) {
        if (player == null) return;
        UUID uuid = player.getUUID();
        PlayerAttributeData data = PlayerAttributeStorage.getOrCreate(uuid, player.getName().getString());
        data.skillPointsAvailable = AdventureLevelManager.clampUnsigned(value);
        PlayerAttributeStorage.markDirty(uuid);
        syncToClient(player);
    }

    public static void resetAttributes(ServerPlayer player) {
        if (player == null) return;
        UUID uuid = player.getUUID();
        PlayerAttributeData data = PlayerAttributeStorage.getOrCreate(uuid, player.getName().getString());
        data.skillPointsAvailable = 0;
        data.clearAttributes();
        for (String key : PlayerAttributeData.ATTRIBUTE_KEYS) {
            applySingleAttribute(player, key, 0);
        }
        removeLegacyModifiers(player);
        OXYGEN_ACCUMULATORS.remove(uuid);
        PlayerAttributeStorage.markDirty(uuid);
        syncToClient(player);
    }

    private static long saturatedAdd(long a, long b) {
        long max = AdventureLevelManager.UNSIGNED_INT_MAX;
        if (a >= max - b) return max;
        return a + b;
    }

    public static int getAttributePoints(UUID uuid, String key) {
        PlayerAttributeData data = PlayerAttributeStorage.get(uuid);
        if (data == null) return 0;
        return data.get(key);
    }

    public static float getHealingMultiplier(UUID uuid) {
        return 1.0f + getAttributePoints(uuid, "healingAmplification") * 0.01f;
    }

    public static float getOxygenConsumptionMultiplier(UUID uuid) {
        return Math.max(0f, 1.0f - getAttributePoints(uuid, "oxygenConsumption") * 0.01f);
    }

    public static float getSatietyConsumptionMultiplier(UUID uuid) {
        return Math.max(0f, 1.0f - getAttributePoints(uuid, "satietyConsumption") * 0.01f);
    }

    /** 将单次基础氧气消耗按比例减缓，并把小数部分累计到后续 tick。 */
    public static int applyOxygenConsumption(UUID uuid, int baseDecrease) {
        if (baseDecrease <= 0) return 0;
        float multiplier = getOxygenConsumptionMultiplier(uuid);
        if (multiplier >= 1.0f) return baseDecrease;
        double accumulated = OXYGEN_ACCUMULATORS.getOrDefault(uuid, 0.0) + baseDecrease * multiplier;
        int decrease = (int) Math.floor(accumulated);
        OXYGEN_ACCUMULATORS.put(uuid, accumulated - decrease);
        return decrease;
    }
}
