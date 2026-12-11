package top.csituka.youzaiworldcore.pet.command;

import top.csituka.youzaiworldcore.luckperms.CommandPermissions;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.commands.arguments.GameProfileArgument;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.NameAndId;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.animal.wolf.Wolf;
import top.csituka.youzaiworldcore.account.util.AuthPlayerHelper;
import top.csituka.youzaiworldcore.dimensionalinventories.PoolPets;
import top.csituka.youzaiworldcore.luckperms.LuckPermsHelper;
import top.csituka.youzaiworldcore.pet.*;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.util.*;
import java.util.stream.Collectors;

/**
 * 宠物管理命令 — {@code /yzwc pet ...}
 * <p>
 * 采用 Brigadier 框架实现，所有权限检查通过 {@link LuckPermsHelper} 统一管理。
 * 命令执行前置硬性规则：所有涉及 {@code <内部名称>} 参数的命令，
 * 第一步必须通过全局注册表进行名称匹配。
 * </p>
 */
@SuppressWarnings("null")
public class PetCommand {

    private static final String MODULE = "PetCommand";

    private PetCommand() {
    }

    // ===== 权限节点 =====
    public static final String PERMISSION_PET_LIST = "youzaiworldcore.command.pet.list";
    public static final String PERMISSION_PET_SET = "youzaiworldcore.command.pet.set";
    public static final String PERMISSION_PET_HIGHLIGHT = "youzaiworldcore.command.pet.highlight";

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        DebugLogger.SERVER.entering(MODULE, "register");

        // 建议提供者：列出玩家所有的宠物内部名称
        SuggestionProvider<CommandSourceStack> petNameSuggestions = (ctx, builder) -> {
            CommandSourceStack source = ctx.getSource();
            if (!source.isPlayer()) {
                return builder.buildFuture();
            }
            ServerPlayer player = source.getPlayerOrException();
            PetGlobalState state = PetGlobalState.get(player.level().getServer());
            List<PetEntry> pets = state.findByOwner(player.getUUID());
            for (PetEntry pet : pets) {
                builder.suggest(pet.internalName());
            }
            return builder.buildFuture();
        };

        dispatcher.register(Commands.literal("yzwc")
                .then(Commands.literal("pet")
                        .requires(source -> {
                            ServerPlayer player = source.getPlayer();
                            return player == null || (!player.hasDisconnected()
                                    && !AuthPlayerHelper.shouldBlockActions(player));
                        })
                        .then(Commands.literal("list")
                                .requires(src -> LuckPermsHelper.checkPermission(
                                        src, PERMISSION_PET_LIST, CommandPermissions.LEVEL_ALL))
                                .executes(PetCommand::executeList)
                        )
                        .then(Commands.literal("set")
                                .then(Commands.argument("internalName", StringArgumentType.word())
                                        .suggests(petNameSuggestions)
                                        .then(Commands.literal("rename")
                                                .requires(src -> LuckPermsHelper.checkPermission(
                                                        src, PERMISSION_PET_SET, CommandPermissions.LEVEL_ALL))
                                                .then(Commands.argument("newDisplayName", StringArgumentType.string())
                                                        .executes(PetCommand::executeRename)
                                                )
                                        )
                                        .then(Commands.literal("mode")
                                                .requires(src -> LuckPermsHelper.checkPermission(
                                                        src, PERMISSION_PET_SET, CommandPermissions.LEVEL_ALL))
                                                .then(Commands.argument("mode", StringArgumentType.word())
                                                        .suggests((ctx, builder) -> {
                                                            var pet = PetGlobalState.get(ctx.getSource().getServer())
                                                                    .findByInternalName(StringArgumentType.getString(ctx, "internalName")
                                                                            .toUpperCase(Locale.ROOT))
                                                                    .orElse(null);
                                                            return SuggestionContext.suggest(pet == null ? java.util.stream.Stream.empty()
                                                                    : pet.availableModes().stream().map(PetMode::getSerializedName), builder);
                                                        })
                                                        .executes(PetCommand::executeSetMode)
                                                )
                                        )
                                        .then(Commands.literal("trust")
                                                .requires(src -> LuckPermsHelper.checkPermission(
                                                        src, PERMISSION_PET_SET, CommandPermissions.LEVEL_ALL))
                                                .then(Commands.literal("add")
                                                        .then(Commands.argument("player", GameProfileArgument.gameProfile())
                                                                .executes(PetCommand::executeTrustAdd)
                                                        )
                                                )
                                                .then(Commands.literal("remove")
                                                        .then(Commands.argument("player", GameProfileArgument.gameProfile())
                                                                .executes(PetCommand::executeTrustRemove)
                                                        )
                                                )
                                                .then(Commands.literal("list")
                                                        .executes(PetCommand::executeTrustList)
                                                )
                                        )
                                        .then(Commands.literal("release_life")
                                                .requires(src -> LuckPermsHelper.checkPermission(
                                                        src, PERMISSION_PET_SET, CommandPermissions.LEVEL_ALL))
                                                .executes(ctx -> executeReleaseLife(ctx, false))
                                                .then(Commands.argument("force", BoolArgumentType.bool())
                                                        .executes(ctx -> executeReleaseLife(
                                                                ctx, BoolArgumentType.getBool(ctx, "force")))
                                                )
                                        )
                                        .then(Commands.literal("transfer")
                                                .requires(src -> LuckPermsHelper.checkPermission(
                                                        src, PERMISSION_PET_SET, CommandPermissions.LEVEL_ALL))
                                                .then(Commands.argument("newOwner", GameProfileArgument.gameProfile())
                                                        .executes(PetCommand::executeTransfer)
                                                )
                                        )
                                )
                        )
                        .then(Commands.literal("highlight")
                                .requires(src -> LuckPermsHelper.checkPermission(
                                        src, PERMISSION_PET_HIGHLIGHT, CommandPermissions.LEVEL_ALL))
                                .then(Commands.argument("internalName", StringArgumentType.word())
                                        .suggests(petNameSuggestions)
                                        .executes(PetCommand::executeHighlight)
                                )
                        )
                )
        );

        DebugLogger.SERVER.exiting(MODULE, "register");
    }

    // ==================== 命令执行方法 ====================

    // ===== 1. 查看宠物列表 =====

    private static int executeList(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        DebugLogger.SERVER.entering(MODULE, "executeList");
        CommandSourceStack source = ctx.getSource();

        if (!source.isPlayer()) {
            source.sendFailure(Component.translatable("youzaiworldcore.message.command.player_only"));
            DebugLogger.SERVER.exiting(MODULE, "executeList", "0 (console)");
            return 0;
        }

        ServerPlayer player = source.getPlayerOrException();
        PetGlobalState state = PetGlobalState.get(player.level().getServer());

        List<PetEntry> ownedPets = state.findByOwner(player.getUUID());

        List<PetEntry> trustedPets = state.getAllPets().stream()
                .filter(p -> p.trustedPlayers().contains(player.getUUID()))
                .collect(Collectors.toList());

        if (ownedPets.isEmpty() && trustedPets.isEmpty()) {
            source.sendSuccess(() -> Component.translatable(
                    "youzaiworldcore.message.pet.list.empty"), false);
            DebugLogger.SERVER.exiting(MODULE, "executeList", "0 (empty)");
            return 0;
        }

        // 显示格式：
        // 若查看者 == 主人: [内部名称] 显示名称
        // 若查看者 ∈ 信任列表: [内部名称] <主人>/显示名称
        source.sendSuccess(() -> Component.translatable(
                "youzaiworldcore.message.pet.list.header",
                ownedPets.size() + trustedPets.size()), false);

        for (PetEntry pet : ownedPets) {
            source.sendSuccess(() -> formatListEntry(pet, ""), false);
        }

        for (PetEntry pet : trustedPets) {
            String ownerName = player.level().getServer().getPlayerList()
                    .getPlayer(pet.ownerUUID()) != null
                    ? player.level().getServer().getPlayerList().getPlayer(pet.ownerUUID()).getName().getString()
                    : pet.ownerUUID().toString().substring(0, 8) + "...";
            final String owner = ownerName;
            source.sendSuccess(() -> formatListEntry(pet, "§7<" + owner + ">/"), false);
        }

        DebugLogger.SERVER.exiting(MODULE, "executeList", "1");
        return 1;
    }

    private static Component formatListEntry(PetEntry pet, String ownerPrefix) {
        Component detail = pet.hasCombatMode() ? Component.literal(pet.mode().getSerializedName())
                : Component.translatable(pet.entityType().toLanguageKey("entity"));
        return Component.literal(" §7[" + pet.internalName() + "] " + ownerPrefix + "§f" + pet.displayName() + " §7(")
                .append(detail).append(") §8" + pet.formattedTameTime());
    }

    // ===== 2. 命令辅助：通过内部名称查找宠物 =====

    /**
     * 根据内部名称查找宠物，并进行权限验证。
     *
     * @param ctx          命令上下文
     * @param internalName 内部名称
     * @return Optional 包含 PetEntry 和验证结果
     */
    private static ValidationResult validatePetAccess(CommandContext<CommandSourceStack> ctx,
            String internalName) throws CommandSyntaxException {
        CommandSourceStack source = ctx.getSource();
        if (!source.isPlayer()) {
            return new ValidationResult(null, "youzaiworldcore.message.command.player_only");
        }
        ServerPlayer player = source.getPlayerOrException();
        PetGlobalState state = PetGlobalState.get(player.level().getServer());

        // 严格优先匹配内部名称
        Optional<PetEntry> optEntry = state.findByInternalName(internalName.toUpperCase(Locale.ROOT));
        if (optEntry.isEmpty()) {
            return new ValidationResult(null,
                    "youzaiworldcore.message.pet.not_found", internalName);
        }

        PetEntry entry = optEntry.get();

        if (!entry.isOwner(player.getUUID())) {
            return new ValidationResult(null,
                    "youzaiworldcore.message.pet.not_owner");
        }

        return new ValidationResult(entry, null);
    }

    private record ValidationResult(PetEntry entry, String errorKey, Object... errorArgs) {
        ValidationResult(PetEntry entry, String errorKey, Object... errorArgs) {
            this.entry = entry;
            this.errorKey = errorKey;
            this.errorArgs = errorArgs;
        }

        boolean hasError() {
            return errorKey != null;
        }
    }

    // ===== 3. 重命名 =====

    private static int executeRename(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        DebugLogger.SERVER.entering(MODULE, "executeRename");
        CommandSourceStack source = ctx.getSource();

        String internalName = StringArgumentType.getString(ctx, "internalName").toUpperCase(Locale.ROOT);
        String newDisplayName = PetEntry.limitDisplayName(StringArgumentType.getString(ctx, "newDisplayName"));

        ValidationResult vr = validatePetAccess(ctx, internalName);
        if (vr.hasError()) {
            source.sendFailure(Component.translatable(vr.errorKey(), vr.errorArgs()));
            DebugLogger.SERVER.exiting(MODULE, "executeRename", "0 (access denied)");
            return 0;
        }

        PetEntry entry = vr.entry();
        ServerPlayer player = source.getPlayerOrException();
        PetGlobalState state = PetGlobalState.get(player.level().getServer());

        // 自我变更豁免：新名与当前显示名相同 → 视为取消
        if (newDisplayName.equals(entry.displayName())) {
            source.sendSuccess(() -> Component.translatable(
                    "youzaiworldcore.message.pet.rename.no_change"), false);
            DebugLogger.SERVER.exiting(MODULE, "executeRename", "1 (no change)");
            return 1;
        }

        List<PetEntry> ownedPets = state.findByOwner(entry.ownerUUID());
        boolean nameTaken = ownedPets.stream()
                .anyMatch(p -> !p.entityUUID().equals(entry.entityUUID())
                        && p.displayName().equals(newDisplayName));
        if (nameTaken) {
            source.sendFailure(Component.translatable(
                    "youzaiworldcore.message.pet.rename.duplicate", newDisplayName));
            DebugLogger.SERVER.exiting(MODULE, "executeRename", "0 (duplicate)");
            return 0;
        }

        PetEntry updated = entry.withDisplayName(newDisplayName);
        state.updatePet(updated);

        // 如果实体已加载，同步修改
        Mob pet = PetUtils.findLoadedPet(player.level().getServer(), updated);
        if (pet != null) {
            PetEventHandler.syncDisplayName(pet, updated);
        }

        source.sendSuccess(() -> Component.translatable(
                "youzaiworldcore.message.pet.rename.success",
                internalName, newDisplayName), false);

        DebugLogger.SERVER.info(MODULE, "重命名: [{}] -> {}", internalName, newDisplayName);
        DebugLogger.SERVER.exiting(MODULE, "executeRename", "1");
        return 1;
    }

    // ===== 4. 设置模式 =====

    private static int executeSetMode(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        DebugLogger.SERVER.entering(MODULE, "executeSetMode");
        CommandSourceStack source = ctx.getSource();

        String internalName = StringArgumentType.getString(ctx, "internalName").toUpperCase(Locale.ROOT);
        String modeStr = StringArgumentType.getString(ctx, "mode");

        PetMode newMode;
        try {
            newMode = PetMode.fromString(modeStr);
        } catch (IllegalArgumentException e) {
            source.sendFailure(Component.translatable(
                    "youzaiworldcore.message.pet.mode.invalid", modeStr));
            DebugLogger.SERVER.exiting(MODULE, "executeSetMode", "0 (invalid mode)");
            return 0;
        }

        ValidationResult vr = validatePetAccess(ctx, internalName);
        if (vr.hasError()) {
            source.sendFailure(Component.translatable(vr.errorKey(), vr.errorArgs()));
            DebugLogger.SERVER.exiting(MODULE, "executeSetMode", "0 (access denied)");
            return 0;
        }

        PetEntry entry = vr.entry();
        ServerPlayer player = source.getPlayerOrException();
        PetGlobalState state = PetGlobalState.get(player.level().getServer());

        if (!entry.availableModes().contains(newMode)) {
            source.sendFailure(Component.translatable("youzaiworldcore.message.pet.mode.unavailable"));
            return 0;
        }
        if (newMode != entry.mode()) {
            PetEntry updated = entry.withMode(newMode);
            state.updatePet(updated);
            Mob pet = PetUtils.findLoadedPet(player.level().getServer(), updated);
            if (pet instanceof Wolf wolf) {
                PetModeController.stopCombat(wolf);
            } else if (pet != null) {
                PetEventHandler.applyMode(pet, updated);
            } else if (updated.isStationary()) {
                PoolPets.stationShoulderPet(player, updated.entityUUID());
            }
        }

        source.sendSuccess(() -> Component.translatable(
                "youzaiworldcore.message.pet.mode.set",
                internalName, newMode.getSerializedName()), false);

        DebugLogger.SERVER.info(MODULE, "设置模式: [{}] -> {}", internalName, newMode);
        DebugLogger.SERVER.exiting(MODULE, "executeSetMode", "1");
        return 1;
    }

    // ===== 5. 管理信任列表 =====

    private static int executeTrustAdd(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        DebugLogger.SERVER.entering(MODULE, "executeTrustAdd");
        CommandSourceStack source = ctx.getSource();

        String internalName = StringArgumentType.getString(ctx, "internalName").toUpperCase(Locale.ROOT);

        ValidationResult vr = validatePetAccess(ctx, internalName);
        if (vr.hasError()) {
            source.sendFailure(Component.translatable(vr.errorKey(), vr.errorArgs()));
            DebugLogger.SERVER.exiting(MODULE, "executeTrustAdd", "0 (access denied)");
            return 0;
        }

        PetEntry entry = vr.entry();
        ServerPlayer player = source.getPlayerOrException();

        Collection<NameAndId> profiles;
        try {
            profiles = GameProfileArgument.getGameProfiles(ctx, "player");
        } catch (Exception e) {
            source.sendFailure(Component.translatable(
                    "youzaiworldcore.message.pet.trust.player_not_found"));
            DebugLogger.SERVER.exiting(MODULE, "executeTrustAdd", "0 (player not found)");
            return 0;
        }

        if (profiles.isEmpty()) {
            source.sendFailure(Component.translatable(
                    "youzaiworldcore.message.pet.trust.player_not_found"));
            DebugLogger.SERVER.exiting(MODULE, "executeTrustAdd", "0 (no player)");
            return 0;
        }

        NameAndId targetProfile = profiles.iterator().next();
        UUID targetUUID = targetProfile.id();

        if (targetUUID.equals(entry.ownerUUID())) {
            source.sendFailure(Component.translatable(
                    "youzaiworldcore.message.pet.trust.add_owner"));
            DebugLogger.SERVER.exiting(MODULE, "executeTrustAdd", "0 (add owner)");
            return 0;
        }

        if (entry.trustedPlayers().contains(targetUUID)) {
            source.sendFailure(Component.translatable(
                    "youzaiworldcore.message.pet.trust.already_added"));
            DebugLogger.SERVER.exiting(MODULE, "executeTrustAdd", "0 (already added)");
            return 0;
        }

        Set<UUID> newTrust = new HashSet<>(entry.trustedPlayers());
        newTrust.add(targetUUID);
        PetEntry updated = entry.withTrustedPlayers(newTrust);
        PetGlobalState state = PetGlobalState.get(player.level().getServer());
        state.updatePet(updated);

        source.sendSuccess(() -> Component.translatable(
                "youzaiworldcore.message.pet.trust.added",
                targetProfile.name(), internalName), false);

        DebugLogger.SERVER.info(MODULE, "信任添加: [{}] +{}", internalName, targetUUID);
        DebugLogger.SERVER.exiting(MODULE, "executeTrustAdd", "1");
        return 1;
    }

    private static int executeTrustRemove(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        DebugLogger.SERVER.entering(MODULE, "executeTrustRemove");
        CommandSourceStack source = ctx.getSource();

        String internalName = StringArgumentType.getString(ctx, "internalName").toUpperCase(Locale.ROOT);

        ValidationResult vr = validatePetAccess(ctx, internalName);
        if (vr.hasError()) {
            source.sendFailure(Component.translatable(vr.errorKey(), vr.errorArgs()));
            DebugLogger.SERVER.exiting(MODULE, "executeTrustRemove", "0 (access denied)");
            return 0;
        }

        PetEntry entry = vr.entry();
        ServerPlayer player = source.getPlayerOrException();

        Collection<NameAndId> profiles;
        try {
            profiles = GameProfileArgument.getGameProfiles(ctx, "player");
        } catch (Exception e) {
            source.sendFailure(Component.translatable(
                    "youzaiworldcore.message.pet.trust.player_not_found"));
            DebugLogger.SERVER.exiting(MODULE, "executeTrustRemove", "0 (player not found)");
            return 0;
        }

        if (profiles.isEmpty()) {
            source.sendFailure(Component.translatable(
                    "youzaiworldcore.message.pet.trust.player_not_found"));
            DebugLogger.SERVER.exiting(MODULE, "executeTrustRemove", "0 (no player)");
            return 0;
        }

        NameAndId targetProfile = profiles.iterator().next();
        UUID targetUUID = targetProfile.id();

        if (targetUUID.equals(entry.ownerUUID())) {
            source.sendFailure(Component.translatable(
                    "youzaiworldcore.message.pet.trust.remove_owner"));
            DebugLogger.SERVER.exiting(MODULE, "executeTrustRemove", "0 (remove owner)");
            return 0;
        }

        if (!entry.trustedPlayers().contains(targetUUID)) {
            source.sendFailure(Component.translatable(
                    "youzaiworldcore.message.pet.trust.not_found"));
            DebugLogger.SERVER.exiting(MODULE, "executeTrustRemove", "0 (not found)");
            return 0;
        }

        Set<UUID> newTrust = new HashSet<>(entry.trustedPlayers());
        newTrust.remove(targetUUID);
        PetEntry updated = entry.withTrustedPlayers(newTrust);
        PetGlobalState state = PetGlobalState.get(player.level().getServer());
        state.updatePet(updated);

        source.sendSuccess(() -> Component.translatable(
                "youzaiworldcore.message.pet.trust.removed",
                targetProfile.name(), internalName), false);

        DebugLogger.SERVER.info(MODULE, "信任移除: [{}] -{}", internalName, targetUUID);
        DebugLogger.SERVER.exiting(MODULE, "executeTrustRemove", "1");
        return 1;
    }

    private static int executeTrustList(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        DebugLogger.SERVER.entering(MODULE, "executeTrustList");
        CommandSourceStack source = ctx.getSource();

        String internalName = StringArgumentType.getString(ctx, "internalName").toUpperCase(Locale.ROOT);

        if (!source.isPlayer()) {
            source.sendFailure(Component.translatable("youzaiworldcore.message.command.player_only"));
            DebugLogger.SERVER.exiting(MODULE, "executeTrustList", "0 (console)");
            return 0;
        }

        ServerPlayer player = source.getPlayerOrException();
        PetGlobalState state = PetGlobalState.get(player.level().getServer());

        Optional<PetEntry> optEntry = state.findByInternalName(internalName);
        if (optEntry.isEmpty()) {
            source.sendFailure(Component.translatable(
                    "youzaiworldcore.message.pet.not_found", internalName));
            DebugLogger.SERVER.exiting(MODULE, "executeTrustList", "0 (not found)");
            return 0;
        }

        PetEntry entry = optEntry.get();

        // 只有主人和信任玩家可以查看信任列表
        if (!entry.isTrustedOrOwner(player.getUUID())) {
            source.sendFailure(Component.translatable(
                    "youzaiworldcore.message.pet.not_owner"));
            DebugLogger.SERVER.exiting(MODULE, "executeTrustList", "0 (no permission)");
            return 0;
        }

        Set<UUID> trusted = entry.trustedPlayers();
        if (trusted.isEmpty()) {
            source.sendSuccess(() -> Component.translatable(
                    "youzaiworldcore.message.pet.trust.empty", internalName), false);
            DebugLogger.SERVER.exiting(MODULE, "executeTrustList", "1 (empty)");
            return 1;
        }

        source.sendSuccess(() -> Component.translatable(
                "youzaiworldcore.message.pet.trust.list_header", internalName, trusted.size()), false);

        MinecraftServer server = player.level().getServer();
        int index = 1;
        for (UUID uuid : trusted) {
            ServerPlayer onlinePlayer = server.getPlayerList().getPlayer(uuid);
            String name = (onlinePlayer != null)
                    ? onlinePlayer.getName().getString()
                    : uuid.toString().substring(0, 8) + "...";
            final int idx = index;
            final String playerName = name;
            source.sendSuccess(() -> Component.literal(
                    String.format(" %d. §e%s", idx, playerName)), false);
            index++;
        }

        DebugLogger.SERVER.exiting(MODULE, "executeTrustList", "1");
        return 1;
    }

    // ===== 6. 高亮追踪 =====

    private static int executeHighlight(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        DebugLogger.SERVER.entering(MODULE, "executeHighlight");
        CommandSourceStack source = ctx.getSource();

        if (!source.isPlayer()) {
            source.sendFailure(Component.translatable("youzaiworldcore.message.command.player_only"));
            DebugLogger.SERVER.exiting(MODULE, "executeHighlight", "0 (console)");
            return 0;
        }

        String internalName = StringArgumentType.getString(ctx, "internalName").toUpperCase(Locale.ROOT);
        ServerPlayer player = source.getPlayerOrException();
        PetGlobalState state = PetGlobalState.get(player.level().getServer());

        Optional<PetEntry> optEntry = state.findByInternalName(internalName);
        if (optEntry.isEmpty()) {
            source.sendFailure(Component.translatable(
                    "youzaiworldcore.message.pet.not_found", internalName));
            DebugLogger.SERVER.exiting(MODULE, "executeHighlight", "0 (not found)");
            return 0;
        }

        PetEntry entry = optEntry.get();

        // 权限校验：信任玩家及以上可用
        if (!entry.isTrustedOrOwner(player.getUUID())) {
            source.sendFailure(Component.translatable(
                    "youzaiworldcore.message.pet.not_trusted_or_owner"));
            DebugLogger.SERVER.exiting(MODULE, "executeHighlight", "0 (no permission)");
            return 0;
        }

        ServerLevel level = player.level();
        Entity entity = level.getEntity(entry.entityUUID());
        if (!(entity instanceof Mob pet) || !entry.entityType().equals(PetUtils.petType(pet))) {
            source.sendFailure(Component.translatable(
                    "youzaiworldcore.message.pet.not_loaded"));
            DebugLogger.SERVER.exiting(MODULE, "executeHighlight", "0 (not loaded)");
            return 0;
        }

        pet.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                net.minecraft.world.effect.MobEffects.GLOWING, 100, 0, false, false));

        source.sendSuccess(() -> Component.translatable(
                "youzaiworldcore.message.pet.highlight.success", internalName), false);

        DebugLogger.SERVER.info(MODULE, "高亮: [{}]", internalName);
        DebugLogger.SERVER.exiting(MODULE, "executeHighlight", "1");
        return 1;
    }

    // ===== 7. 放生 =====

    private static int executeReleaseLife(CommandContext<CommandSourceStack> ctx, boolean force) throws CommandSyntaxException {
        DebugLogger.SERVER.entering(MODULE, "executeReleaseLife", "force=" + force);
        CommandSourceStack source = ctx.getSource();

        String internalName = StringArgumentType.getString(ctx, "internalName").toUpperCase(Locale.ROOT);

        ValidationResult vr = validatePetAccess(ctx, internalName);
        if (vr.hasError()) {
            source.sendFailure(Component.translatable(vr.errorKey(), vr.errorArgs()));
            DebugLogger.SERVER.exiting(MODULE, "executeReleaseLife", "0 (access denied)");
            return 0;
        }

        PetEntry entry = vr.entry();
        ServerPlayer player = source.getPlayerOrException();
        PetGlobalState state = PetGlobalState.get(player.level().getServer());

        if (!force) {
            source.sendFailure(Component.translatable(
                    "youzaiworldcore.message.pet.release.confirm", internalName));
            DebugLogger.SERVER.exiting(MODULE, "executeReleaseLife", "0 (need confirm)");
            return 0;
        }

        MinecraftServer server = player.level().getServer();
        Mob pet = PetUtils.findLoadedPet(server, entry);
        try {
            if (!PoolPets.releaseParked(server, entry, pet)) {
                state.removePet(entry.entityUUID());
                if (pet != null) {
                    PetEventHandler.releasePet(pet);
                }
            }
        } catch (java.io.IOException | RuntimeException error) {
            DebugLogger.SERVER.exception(MODULE, "executeReleaseLife", error);
            source.sendFailure(Component.translatable("youzaiworldcore.message.pet.not_loaded"));
            return 0;
        }

        source.sendSuccess(() -> Component.translatable(
                "youzaiworldcore.message.pet.release.success", internalName), true);

        DebugLogger.SERVER.info(MODULE, "放生: [{}], force={}, entityLoaded={}", internalName, force, pet != null);
        DebugLogger.SERVER.exiting(MODULE, "executeReleaseLife", "1");
        return 1;
    }

    // ===== 8. 转让所有权 =====

    private static int executeTransfer(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        DebugLogger.SERVER.entering(MODULE, "executeTransfer");
        CommandSourceStack source = ctx.getSource();

        String internalName = StringArgumentType.getString(ctx, "internalName").toUpperCase(Locale.ROOT);

        ValidationResult vr = validatePetAccess(ctx, internalName);
        if (vr.hasError()) {
            source.sendFailure(Component.translatable(vr.errorKey(), vr.errorArgs()));
            DebugLogger.SERVER.exiting(MODULE, "executeTransfer", "0 (access denied)");
            return 0;
        }

        PetEntry entry = vr.entry();
        ServerPlayer player = source.getPlayerOrException();

        Collection<NameAndId> newOwnerProfiles;
        try {
            newOwnerProfiles = GameProfileArgument.getGameProfiles(ctx, "newOwner");
        } catch (Exception e) {
            source.sendFailure(Component.translatable(
                    "youzaiworldcore.message.pet.trust.player_not_found"));
            DebugLogger.SERVER.exiting(MODULE, "executeTransfer", "0 (player not found)");
            return 0;
        }

        if (newOwnerProfiles.isEmpty()) {
            source.sendFailure(Component.translatable(
                    "youzaiworldcore.message.pet.trust.player_not_found"));
            DebugLogger.SERVER.exiting(MODULE, "executeTransfer", "0 (no player)");
            return 0;
        }

        NameAndId newOwnerProfile = newOwnerProfiles.iterator().next();
        UUID newOwnerUUID = newOwnerProfile.id();

        if (newOwnerUUID.equals(entry.ownerUUID())) {
            source.sendFailure(Component.translatable(
                    "youzaiworldcore.message.pet.transfer.to_self"));
            DebugLogger.SERVER.exiting(MODULE, "executeTransfer", "0 (to self)");
            return 0;
        }

        PetGlobalState state = PetGlobalState.get(player.level().getServer());

        Set<UUID> newTrust = new HashSet<>();
        newTrust.add(entry.ownerUUID()); // 原主人成为信任成员
        PetEntry updated = entry.withOwner(newOwnerUUID, newTrust);
        var server = player.level().getServer();
        try {
            if (!PoolPets.transferShoulderPet(server, updated)) {
                state.updatePet(updated);
                Mob pet = PetUtils.findLoadedPet(server, updated);
                if (pet != null) {
                    PetEventHandler.syncRegistryToEntity(pet, updated);
                }
            }
        } catch (java.io.IOException | RuntimeException error) {
            DebugLogger.SERVER.exception(MODULE, "executeTransfer", error);
            source.sendFailure(Component.translatable("youzaiworldcore.message.pet.not_loaded"));
            return 0;
        }

        source.sendSuccess(() -> Component.translatable(
                "youzaiworldcore.message.pet.transfer.success",
                internalName, newOwnerProfile.name()), true);

        ServerPlayer newOwner = player.level().getServer().getPlayerList().getPlayer(newOwnerUUID);
        if (newOwner != null && !newOwner.equals(player)) {
            newOwner.sendSystemMessage(Component.translatable(
                    "youzaiworldcore.message.pet.transfer.notify",
                    internalName, player.getName().getString()));
        }

        DebugLogger.SERVER.info(MODULE, "转让: [{}] 原主人={} -> 新主人={}", internalName, entry.ownerUUID(), newOwnerUUID);
        DebugLogger.SERVER.exiting(MODULE, "executeTransfer", "1");
        return 1;
    }
}
