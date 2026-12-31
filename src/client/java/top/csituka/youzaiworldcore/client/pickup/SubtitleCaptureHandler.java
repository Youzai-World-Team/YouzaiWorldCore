package top.csituka.youzaiworldcore.client.pickup;

import top.csituka.youzaiworldcore.util.LogValues;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundEventListener;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.phys.Vec3;
import top.csituka.youzaiworldcore.client.pickup.display.SubtitleDisplayEntry;
import top.csituka.youzaiworldcore.util.DebugLogger;

/**
 * 声音字幕事件捕获处理器。
 * <p>
 * 实现 {@link SoundEventListener} 接口，监听引擎播放的每个声音事件。
 * 当系统设置中开启了声音字幕时，捕获字幕文本并创建 {@link SubtitleDisplayEntry}
 * 交给 {@link DrawEntriesHandler} 统一渲染，从而与拾取提示共享同一显示区域。
 * </p>
 */
@SuppressWarnings("null")
public final class SubtitleCaptureHandler implements SoundEventListener {

    public static final SubtitleCaptureHandler INSTANCE = new SubtitleCaptureHandler();

    /** 字幕显示时间（毫秒，与原版默认 3000 一致） */
    private static final int DISPLAY_TIME_MS = 3000;

    /** 字幕显示时间（tick，DISPLAY_TIME_MS / 50） */
    private static final int DISPLAY_TIME_TICKS = DISPLAY_TIME_MS / 50;

    private boolean registered = false;

    private SubtitleCaptureHandler() {}

    /**
     * 注册到 {@link SoundManager}。
     */
    public void register(SoundManager soundManager) {
        if (!registered) {
            soundManager.addListener(this);
            registered = true;
            DebugLogger.CLIENT.debug("SubtitleCaptureHandler", "已注册声音字幕监听器");
        }
    }

    /**
     * 从 {@link SoundManager} 注销。
     */
    public void unregister(SoundManager soundManager) {
        if (registered) {
            soundManager.removeListener(this);
            registered = false;
            DebugLogger.CLIENT.debug("SubtitleCaptureHandler", "已注销声音字幕监听器");
        }
    }

    public boolean isRegistered() {
        return registered;
    }

    @Override
    public void onPlaySound(SoundInstance sound, WeighedSoundEvents soundEvent, float range) {
        Component text = soundEvent.getSubtitle();
        if (text == null || range <= 0.0f) return;

        if (DebugLogger.CLIENT.isEnabled(DebugLogger.LEVEL_DEBUG)) {
            DebugLogger.CLIENT.trace("SubtitleCaptureHandler", "字幕事件: {} (range={})", text.getString(), LogValues.decimal(range, 1));
        }

        Vec3 soundPos = new Vec3(sound.getX(), sound.getY(), sound.getZ());

        // 计算方向（相对于当前玩家视角）
        Minecraft client = Minecraft.getInstance();
        Direction dir = Direction.NONE;
        if (client.player != null && !sound.isRelative()) {
            dir = computeDirection(client.player.position(), client.player.getYRot(), soundPos);
        }

        SubtitleDisplayEntry entry = new SubtitleDisplayEntry(text, dir, DISPLAY_TIME_TICKS);
        DrawEntriesHandler.INSTANCE.addEntry(entry.getKey(), entry);
    }

    /**
     * 计算声音相对于玩家视线方向。
     */
    private static Direction computeDirection(Vec3 playerPos, float playerYaw, Vec3 soundPos) {
        // 计算从玩家到声音的方向向量（水平面）
        double dx = soundPos.x - playerPos.x;
        double dz = soundPos.z - playerPos.z;
        if (dx * dx + dz * dz < 1.0) return Direction.NONE; // 太近，无方向指示

        // 原版偏航角 0 面向 +Z，此时 +X 在玩家左侧。投影到玩家坐标系后取主方向。
        double yaw = Math.toRadians(playerYaw);
        double sin = Math.sin(yaw), cos = Math.cos(yaw);
        double forward = dz * cos - dx * sin;
        double left = dx * cos + dz * sin;
        if (Math.abs(left) > Math.abs(forward)) return left > 0 ? Direction.LEFT : Direction.RIGHT;
        return forward > 0 ? Direction.FORWARD : Direction.BEHIND;
    }

    public enum Direction {
        NONE,
        FORWARD,
        LEFT,
        RIGHT,
        BEHIND
    }
}
