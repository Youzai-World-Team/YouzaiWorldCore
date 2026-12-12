package top.csituka.youzaiworldcore.invisibility;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** 主线程内的连接状态；检查快照与原集合隔离，自动显形不会使遍历失效。 */
public final class InvisibilityState {
    private final Set<UUID> hidden = new HashSet<>();
    public boolean hide(UUID uuid) { return hidden.add(uuid); }
    public boolean show(UUID uuid) { return hidden.remove(uuid); }
    public boolean isHidden(UUID uuid) { return hidden.contains(uuid); }
    public boolean isHiddenTo(@Nullable UUID viewer, UUID target) {
        return !target.equals(viewer) && isHidden(target);
    }
    public Set<UUID> snapshot() { return Set.copyOf(hidden); }
    public boolean isEmpty() { return hidden.isEmpty(); }
    public void clear() { hidden.clear(); }
}
