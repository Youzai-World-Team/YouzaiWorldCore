package top.csituka.youzaiworldcore.mixin.invisibility;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.List;
import java.util.function.Predicate;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.selector.EntitySelector;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import top.csituka.youzaiworldcore.invisibility.InvisibilityManager;

/** 玩家选择器在排序和数量限制之前过滤，同时覆盖直接输入姓名或 UUID。 */
@Mixin(EntitySelector.class)
public abstract class InvisibilityEntitySelectorMixin {
    @Unique private static final ThreadLocal<CommandSourceStack> youzaiworldcore$source = new ThreadLocal<>();

    @WrapMethod(method = "findPlayers")
    private List<ServerPlayer> youzaiworldcore$findVisiblePlayers(CommandSourceStack source,
            Operation<List<ServerPlayer>> original) {
        var previous = youzaiworldcore$source.get();
        youzaiworldcore$source.set(source);
        try {
            var players = original.call(source);
            return source.isPlayer() ? players.stream()
                    .filter(player -> InvisibilityManager.canSee(source.getPlayer(), player.getUUID())).toList() : players;
        } finally { youzaiworldcore$restoreSource(previous); }
    }

    @WrapMethod(method = "findEntities")
    private List<? extends Entity> youzaiworldcore$findVisibleEntities(CommandSourceStack source,
            Operation<List<? extends Entity>> original) {
        var previous = youzaiworldcore$source.get();
        youzaiworldcore$source.set(source);
        try {
            var entities = original.call(source);
            return source.isPlayer() ? entities.stream()
                    .filter(entity -> !(entity instanceof ServerPlayer)
                            || InvisibilityManager.canSee(source.getPlayer(), entity.getUUID())).toList() : entities;
        } finally { youzaiworldcore$restoreSource(previous); }
    }

    @Inject(method = "getPredicate", at = @At("RETURN"), cancellable = true)
    private void youzaiworldcore$filterBeforeLimit(CallbackInfoReturnable<Predicate<Entity>> cir) {
        var source = youzaiworldcore$source.get();
        if (source != null && source.isPlayer()) {
            cir.setReturnValue(cir.getReturnValue().and(entity -> !(entity instanceof ServerPlayer)
                    || InvisibilityManager.canSee(source.getPlayer(), entity.getUUID())));
        }
    }

    @Unique
    private static void youzaiworldcore$restoreSource(CommandSourceStack previous) {
        if (previous == null) youzaiworldcore$source.remove();
        else youzaiworldcore$source.set(previous);
    }
}
