package top.csituka.youzaiworldcore.mixin.invisibility;

import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import java.util.List;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import top.csituka.youzaiworldcore.invisibility.InvisibilityManager;

/** 服务器列表中的在线人数和抽样姓名使用同一过滤名单。 */
@Mixin(MinecraftServer.class)
public abstract class InvisibilityStatusMixin {
    @ModifyExpressionValue(method = "buildPlayerStatus", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/server/players/PlayerList;getPlayers()Ljava/util/List;"))
    private List<ServerPlayer> youzaiworldcore$publicPlayerList(List<ServerPlayer> original) {
        return original.stream().filter(player -> !InvisibilityManager.isInvisible(player)).toList();
    }
}
