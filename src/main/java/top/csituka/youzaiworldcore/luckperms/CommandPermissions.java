package top.csituka.youzaiworldcore.luckperms;

import net.minecraft.server.permissions.Permission;
import net.minecraft.server.permissions.PermissionCheck;
import net.minecraft.server.permissions.PermissionLevel;

/** 保留原有命令的 OP 等级回退，使用 26.4 的权限检查接口。 */
public final class CommandPermissions {
    public static final PermissionCheck LEVEL_ALL = PermissionCheck.AlwaysPass.INSTANCE;
    public static final PermissionCheck LEVEL_MODERATORS = level(PermissionLevel.MODERATORS);
    public static final PermissionCheck LEVEL_GAMEMASTERS = level(PermissionLevel.GAMEMASTERS);
    public static final PermissionCheck LEVEL_ADMINS = level(PermissionLevel.ADMINS);
    public static final PermissionCheck LEVEL_OWNERS = level(PermissionLevel.OWNERS);

    private CommandPermissions() { }

    private static PermissionCheck level(PermissionLevel level) {
        return new PermissionCheck.Require(new Permission.HasCommandLevel(level));
    }
}
