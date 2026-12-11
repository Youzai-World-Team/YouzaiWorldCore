package top.csituka.youzaiworldcore.util;

import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;

/** 26.4 不再暴露的原版方块音效常量；沿用原先的声音资源 ID。 */
public final class VanillaSoundEvents {
    public static final SoundEvent STONE_PLACE = sound("block.stone.place");
    public static final SoundEvent LADDER_PLACE = sound("block.ladder.place");
    public static final SoundEvent ANCIENT_DEBRIS_BREAK = sound("block.ancient_debris.break");

    private VanillaSoundEvents() { }

    private static SoundEvent sound(String id) {
        return SoundEvent.createVariableRangeEvent(Identifier.withDefaultNamespace(id));
    }
}
