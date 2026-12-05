package top.csituka.youzaiworldcore.client.screen;

import static top.csituka.youzaiworldcore.luckperms.LuckPermsHelper.*;

import java.util.List;
import top.csituka.youzaiworldcore.pet.command.PetCommand;

/** 常用指令对应的权限节点。显示名称描述节点实际控制的操作。 */
final class PermissionCommandDirectory {
        record Command(String label, String command, String permission) {
        }

        enum Branch {
                @SuppressWarnings("null")
                TRAVEL("travel", List.of(
                                new Command("tpa", "/tpa", PERMISSION_TPA),
                                new Command("world_teleport", "/yzwc teleport_world", PERMISSION_TELEPORT_WORLD),
                                new Command("world_pool", "/yzwc world_pool", "youzaiworldcore.command.world_pool"),
                                new Command("anchors", "/yzwc teleport_anchor", PERMISSION_TELEPORT_ANCHOR))),
                @SuppressWarnings("null")
                PLAYER("player", List.of(
                                new Command("afk", "/yzwc afk", PERMISSION_AFK_USE),
                                new Command("damage_numbers", "/yzwc function damage_numbers",
                                                PERMISSION_DAMAGE_NUMBERS),
                                new Command("pet_list", "/yzwc pet list", PetCommand.PERMISSION_PET_LIST),
                                new Command("pet_set", "/yzwc pet set", PetCommand.PERMISSION_PET_SET),
                                new Command("pet_highlight", "/yzwc pet highlight",
                                                PetCommand.PERMISSION_PET_HIGHLIGHT))),
                @SuppressWarnings("null")
                ACCOUNT("account", List.of(
                                new Command("afk_admin", "/yzwc afk", PERMISSION_AFK_ADMIN),
                                new Command("create", "/yzwc account mgr create", PERMISSION_ACCOUNT_MGR_CREATE),
                                new Command("reset_password", "/yzwc account mgr reset_password",
                                                PERMISSION_ACCOUNT_MGR_RESET_PASSWORD),
                                new Command("cooldown_status", "/yzwc account mgr login_cooldown status",
                                                PERMISSION_ACCOUNT_MGR_LOGIN_COOLDOWN_STATUS),
                                new Command("cooldown_unlock", "/yzwc account mgr login_cooldown unlock",
                                                PERMISSION_ACCOUNT_MGR_LOGIN_COOLDOWN_UNLOCK))),
                @SuppressWarnings("null")
                SERVER("server", List.of(
                                new Command("events_view", "/yzwc event", PERMISSION_EVENT_QUERY),
                                new Command("events_change", "/yzwc event enable / settings", PERMISSION_EVENT_SET),
                                new Command("backup", "/yzwc backup", PERMISSION_BACKUP_ADMIN),
                                new Command("reload", "/yzwc reload", PERMISSION_RELOAD),
                                new Command("update", "/yzwc update", PERMISSION_UPDATE_CHECK)));

                final String label;
                final List<Command> commands;

                Branch(String label, List<Command> commands) {
                        this.label = label;
                        this.commands = commands;
                }
        }

        private PermissionCommandDirectory() {
        }
}
