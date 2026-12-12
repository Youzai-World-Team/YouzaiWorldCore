package top.csituka.youzaiworldcore.invisibility;

import java.util.List;
import net.minecraft.server.level.ServerPlayer;

/** 请求原版追踪器重新判断本维度的观察者，不手工拼装实体出生包。 */
public interface InvisibilityTrackedEntity {
    void youzaiworldcore$refreshVisibility(List<ServerPlayer> players);
}
