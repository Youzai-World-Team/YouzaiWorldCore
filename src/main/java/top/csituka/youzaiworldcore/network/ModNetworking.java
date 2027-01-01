package top.csituka.youzaiworldcore.network;

import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.advancements.triggers.CriteriaTriggers;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.state.BlockState;
import top.csituka.youzaiworldcore.block.TeleportAnchorBlock;
import top.csituka.youzaiworldcore.block.entity.FlyBeaconBlockEntity;
import top.csituka.youzaiworldcore.block.entity.LargeSignBlockEntity;
import top.csituka.youzaiworldcore.block.entity.TeleportAnchorBlockEntity;
import top.csituka.youzaiworldcore.block.entity.WirelessRedstoneBlockEntity;
import top.csituka.youzaiworldcore.data.TeleportAnchorManager;
import top.csituka.youzaiworldcore.data.TeleportAnchorData;
import top.csituka.youzaiworldcore.item.tool.TeleportStoneItem;
import top.csituka.youzaiworldcore.item.tool.WarpScrollItem;
import top.csituka.youzaiworldcore.network.TeleportAnchorListPayload.EntryType;
import top.csituka.youzaiworldcore.config.DoubleDoorsState;
import top.csituka.youzaiworldcore.config.FunctionToggleManager;
import top.csituka.youzaiworldcore.afk.AfkManager;
import top.csituka.youzaiworldcore.dimensionalinventories.DimensionPoolManager;
import top.csituka.youzaiworldcore.dimensionalinventories.WorldPoolTeleportPayload;
import top.csituka.youzaiworldcore.invisibility.InvisibilityManager;
import top.csituka.youzaiworldcore.luckperms.LuckPermsHelper;
import top.csituka.youzaiworldcore.redstone.WirelessRedstoneChannel;
import top.csituka.youzaiworldcore.screen.DecompositionTableMenu;
import top.csituka.youzaiworldcore.screen.FlyBeaconMenu;
import top.csituka.youzaiworldcore.skill.AttributeManager;
import top.csituka.youzaiworldcore.respawn.InPlaceRespawnManager;
import top.csituka.youzaiworldcore.cosmetic.CosmeticManager;
import top.csituka.youzaiworldcore.util.DebugLogger;
import top.csituka.youzaiworldcore.util.LargeSignTextRules;
import top.csituka.youzaiworldcore.util.LoadedChunks;
import top.csituka.youzaiworldcore.account.data.AccountDataStorage;
import top.csituka.youzaiworldcore.account.util.AuthPlayerHelper;
import top.csituka.youzaiworldcore.mail.Mail;
import top.csituka.youzaiworldcore.mail.MailApiClient;
import top.csituka.youzaiworldcore.mail.MailAttachment;
import top.csituka.youzaiworldcore.mail.MailManager;
import top.csituka.youzaiworldcore.mail.MailPermissionHelper;
import top.csituka.youzaiworldcore.mail.MailRef;
import top.csituka.youzaiworldcore.mail.MailSettings;
import top.csituka.youzaiworldcore.mail.TargetSpec;
import top.csituka.youzaiworldcore.netmusic.NetMusicPackets;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets;
import top.csituka.youzaiworldcore.netmusic.NetMusicServer;
import eu.pb4.trinkets.api.TrinketsApi;
import eu.pb4.trinkets.api.TrinketAttachment;
import eu.pb4.trinkets.api.TrinketInventory;
import eu.pb4.trinkets.api.TrinketSlotAccess;
import eu.pb4.trinkets.impl.TrinketUtilities;
import top.csituka.youzaiworldcore.util.TrinketHelper;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

@SuppressWarnings({"null", "unused"})
public class ModNetworking {
    private static final DebugLogger.ModuleLogger MOD_LOG = DebugLogger.SERVER.module("ModNetworking");

    
    public static void initialize() {
        ServerPlayNetworking.registerGlobalReceiver(CloudGatePackets.Watch.ID, (payload, context) -> context.server().execute(() -> {
            if (ServerPlayNetworking.canSend(context.player(), CloudGatePackets.View.ID)
                    && ServerPlayNetworking.canSend(context.player(), CloudGatePackets.Column.ID)) {
                top.csituka.youzaiworldcore.realm.CloudGateStream.watch(context.player(), payload);
            }
        }));
        ServerPlayNetworking.registerGlobalReceiver(ChatPrivacyPayload.ID, (payload, context) ->
                context.server().execute(() -> top.csituka.youzaiworldcore.chat.privacy.ChatPrivacyServer.receive(context.player(), payload)));
        ServerPlayNetworking.registerGlobalReceiver(ChatChannelPayload.ID, (payload, context) ->
                context.server().execute(() -> top.csituka.youzaiworldcore.chat.ChatChannelRouter.receive(context.player(), payload)));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                top.csituka.youzaiworldcore.chat.ChatChannelRouter.clear(handler.getPlayer().getUUID()));
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents.SERVER_STOPPED.register(server ->
                top.csituka.youzaiworldcore.chat.ChatChannelRouter.clear());
        ServerPlayNetworking.registerGlobalReceiver(GuideBookPackets.Action.ID, (payload, context) ->
                context.server().execute(() -> top.csituka.youzaiworldcore.guidebook.GuideBookManager.receive(context.player(), payload)));
        DebugLogger.SERVER.entering("ModNetworking", "initialize");
        ServerPlayNetworking.registerGlobalReceiver(ChatLocalRecordPayload.ID, (payload, context) ->
                context.server().execute(() -> top.csituka.youzaiworldcore.chat.ChatArchive.local(context.player(), payload)));

        ServerPlayNetworking.registerGlobalReceiver(NetMusicMenuPackets.Request.ID, (payload, context) ->
                context.server().execute(() -> NetMusicServer.receiveMenu(context.player(), payload)));
        ServerPlayNetworking.registerGlobalReceiver(NetMusicMenuPackets.PlayerPickerRequest.ID, (payload, context) ->
                context.server().execute(() -> NetMusicServer.receivePlayerPicker(context.player(), payload)));
        ServerPlayNetworking.registerGlobalReceiver(NetMusicPackets.QueuePart.ID, (payload, context) ->
                context.server().execute(() -> NetMusicServer.receiveQueue(context.player(), payload)));
        ServerPlayNetworking.registerGlobalReceiver(NetMusicPackets.InviteReply.ID, (payload, context) ->
                context.server().execute(() -> NetMusicServer.receiveInvite(context.player(), payload)));

        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) ->
                top.csituka.youzaiworldcore.tpa.TpaManager.clear(handler.getPlayer().getUUID()));

        ServerPlayNetworking.registerGlobalReceiver(MapViewRequestPayload.ID, (payload, context) -> {
            var player = context.player(); var server = player.level().getServer();
            if (server != null) server.execute(() -> top.csituka.youzaiworldcore.map.MapServerManager.request(player, payload));
        });
        ServerPlayNetworking.registerGlobalReceiver(MapMobQueryPayload.ID, (payload, context) -> {
            var player = context.player(); var server = player.level().getServer();
            if (server != null) server.execute(() -> top.csituka.youzaiworldcore.map.MapMobRadarServer.query(player, payload));
        });
        ServerPlayNetworking.registerGlobalReceiver(MapSocialPayload.ID, (payload, context) -> {
            var player = context.player(); var server = player.level().getServer();
            if (server != null) server.execute(() -> {
                if (top.csituka.youzaiworldcore.map.MapServerManager.socialEligible(player))
                    top.csituka.youzaiworldcore.map.MapSocialManager.handle(player, payload);
            });
        });
        ServerPlayNetworking.registerGlobalReceiver(MapActionPayload.ID, (payload, context) -> {
            var player = context.player(); var server = player.level().getServer();
            if (server != null) server.execute(() -> top.csituka.youzaiworldcore.map.MapServerManager.receiveAction(player, payload));
        });
        DebugLogger.SERVER.debug("ModNetworking", "已注册地图订阅与公共操作接收器");

        // ===== 服务端接收处理器 =====
        ServerPlayNetworking.registerGlobalReceiver(AuthRequestPayload.ID, (payload, context) -> {
            var player = context.player();
            var server = player.level().getServer();
            if (server == null) return;
            server.execute(() -> {
                if (((top.csituka.youzaiworldcore.account.data.PlayerAuthAccess) (Object) player)
                        .yzwc$canSkipAuth()) {
                    return;
                }
                if (payload.action() == AuthRequestPayload.Action.LOGIN) {
                    top.csituka.youzaiworldcore.account.command.AccountCommands.executeLoginPayload(
                            player, payload.password());
                } else {
                    top.csituka.youzaiworldcore.account.command.AccountCommands.executeRegisterPayload(
                            player, payload.password(), payload.confirmation());
                }
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(RegistrationEmailRequestPayload.ID, (payload, context) -> {
            var player = context.player();
            var server = player.level().getServer();
            if (server == null) return;
            server.execute(() -> {
                var authPlayer = (top.csituka.youzaiworldcore.account.data.PlayerAuthAccess) (Object) player;
                if (authPlayer.yzwc$canSkipAuth() || authPlayer.yzwc$isAuthenticated()) return;
                if (payload.action() == RegistrationEmailRequestPayload.Action.SEND_CODE) {
                    top.csituka.youzaiworldcore.account.command.AccountCommands
                            .executeRegistrationEmailSendPayload(player, payload.sessionId(), payload.value());
                } else {
                    top.csituka.youzaiworldcore.account.command.AccountCommands
                            .executeRegistrationEmailVerifyPayload(player, payload.sessionId(), payload.value());
                }
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(PasswordResetRequestPayload.ID, (payload, context) -> {
            var player = context.player();
            var server = player.level().getServer();
            if (server == null) return;
            server.execute(() -> {
                var authPlayer = (top.csituka.youzaiworldcore.account.data.PlayerAuthAccess) (Object) player;
                if (authPlayer.yzwc$canSkipAuth() || authPlayer.yzwc$isAuthenticated()) return;
                if (payload.action() == PasswordResetRequestPayload.Action.SEND_CODE) {
                    top.csituka.youzaiworldcore.account.command.AccountCommands
                            .executePasswordResetSendPayload(player, payload.email());
                } else {
                    top.csituka.youzaiworldcore.account.command.AccountCommands
                            .executePasswordResetVerifyPayload(
                                    player, payload.sessionId(), payload.code(), payload.newPassword());
                }
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(AccountManagementRequestPayload.ID, (payload, context) -> {
            var player = context.player();
            var server = player.level().getServer();
            if (server == null) return;
            server.execute(() -> top.csituka.youzaiworldcore.account.command.AccountCommands
                    .executeAccountManagementPayload(player, payload));
        });

        ServerPlayNetworking.registerGlobalReceiver(CosmeticUploadPayload.ID, (payload, context) -> {
            var player = context.player();
            var server = player.level().getServer();
            if (server != null) {
                server.execute(() -> CosmeticManager.applySnapshot(player, payload));
            }
        });
        ServerPlayNetworking.registerGlobalReceiver(CosmeticRequestPayload.ID, (payload, context) -> {
            var player = context.player();
            var server = player.level().getServer();
            if (server != null) {
                server.execute(() -> CosmeticManager.handleRequest(player, payload.targetUuid()));
            }
        });
        ServerPlayNetworking.registerGlobalReceiver(MojangProfileRequestPayload.ID, (payload, context) -> {
            var player = context.player();
            var server = player.level().getServer();
            if (server != null) {
                server.execute(() -> CosmeticManager.handleMojangProfileRequest(player, payload));
            }
        });

        ServerPlayNetworking.registerGlobalReceiver(TitleStateRequestPayload.ID, (payload, context) -> {
            var player = context.player();
            player.level().getServer().execute(() ->
                    top.csituka.youzaiworldcore.title.TitleManager.refreshPlayer(player, true));
        });

        ServerPlayNetworking.registerGlobalReceiver(TitleEquipPayload.ID, (payload, context) -> {
            var player = context.player();
            player.level().getServer().execute(() ->
                    top.csituka.youzaiworldcore.title.TitleManager.requestEquip(player, payload.titleId()));
        });

        ServerPlayNetworking.registerGlobalReceiver(DecomposeItemPayload.ID, (payload, context) -> {
            DebugLogger.SERVER.entering("ModNetworking", "DecomposeItemPayload handler");
            boolean isDecompositionTable = context.player().containerMenu instanceof DecompositionTableMenu;
            DebugLogger.SERVER.branch("ModNetworking", "containerMenu instanceof DecompositionTableMenu", isDecompositionTable);
            if (isDecompositionTable) {
                DecompositionTableMenu menu = (DecompositionTableMenu) context.player().containerMenu;
                menu.performDecomposition();
            }
            DebugLogger.SERVER.exiting("ModNetworking", "DecomposeItemPayload handler");
        });
        
        ServerPlayNetworking.registerGlobalReceiver(FlyBeaconActivePayload.ID, (payload, context) -> {
            DebugLogger.SERVER.entering("ModNetworking", "FlyBeaconActivePayload handler");
            boolean isFlyBeaconMenu = context.player().containerMenu instanceof FlyBeaconMenu;
            DebugLogger.SERVER.branch("ModNetworking", "containerMenu instanceof FlyBeaconMenu", isFlyBeaconMenu);
            if (isFlyBeaconMenu) {
                FlyBeaconMenu menu = (FlyBeaconMenu) context.player().containerMenu;
                boolean isFlyBeaconBlockEntity = menu.getContainer() instanceof FlyBeaconBlockEntity;
                DebugLogger.SERVER.branch("ModNetworking", "getContainer() instanceof FlyBeaconBlockEntity", isFlyBeaconBlockEntity);
                if (isFlyBeaconBlockEntity) {
                    FlyBeaconBlockEntity blockEntity = (FlyBeaconBlockEntity) menu.getContainer();
                    blockEntity.setActive(payload.active());
                }
            }
            DebugLogger.SERVER.exiting("ModNetworking", "FlyBeaconActivePayload handler");
        });

        // ===== 原地重生请求处理器 =====
        ServerPlayNetworking.registerGlobalReceiver(InPlaceRespawnRequestPayload.ID, (payload, context) -> {
            DebugLogger.SERVER.entering("ModNetworking", "InPlaceRespawnRequestPayload handler");
            var player = context.player();
            player.level().getServer().execute(() -> InPlaceRespawnManager.handleRequest(player));
            DebugLogger.SERVER.exiting("ModNetworking", "InPlaceRespawnRequestPayload handler");
        });

        ServerPlayNetworking.registerGlobalReceiver(TpaResponsePayload.ID, (payload, context) -> {
            var player = context.player();
            player.level().getServer().execute(() -> top.csituka.youzaiworldcore.tpa.TpaManager
                    .respond(player, payload.accept()));
        });

        ServerPlayNetworking.registerGlobalReceiver(AdminMenuRequestPayload.ID, (payload, context) ->
                context.server().execute(() -> AdminMenuHandler.handle(context.player(), payload)));
        ServerPlayNetworking.registerGlobalReceiver(PermissionEditorRequestPayload.ID, (payload, context) ->
                context.server().execute(() -> PermissionEditorHandler.handle(context.player(), payload)));
        ServerPlayNetworking.registerGlobalReceiver(AdminEventRequestPayload.ID, (payload, context) ->
                context.server().execute(() -> AdminEventHandler.handle(context.player(), payload)));

        // ===== 维度池传送处理器 =====
        ServerPlayNetworking.registerGlobalReceiver(WorldPoolMenuRequestPayload.ID, (payload, context) ->
                context.player().level().getServer().execute(() ->
                        top.csituka.youzaiworldcore.dimensionalinventories.WorldPoolMenuService.handle(context.player(), payload)));
        ServerPlayNetworking.registerGlobalReceiver(WorldPoolTeleportPayload.ID, (payload, context) -> {
            DebugLogger.SERVER.entering("ModNetworking", "WorldPoolTeleportPayload handler");
            DebugLogger.SERVER.debug("ModNetworking", "Teleporting player to pool: " + payload.poolId());
            context.player().level().getServer().execute(() -> {
                var player = context.player();
                if (!player.hasDisconnected() && !AuthPlayerHelper.shouldBlockActions(player)) {
                    DimensionPoolManager.teleportToPool(player, payload.poolId());
                }
            });
            DebugLogger.SERVER.exiting("ModNetworking", "WorldPoolTeleportPayload handler");
        });

        // ===== 传送锚点传送处理器 =====
        ServerPlayNetworking.registerGlobalReceiver(TeleportAnchorTeleportPayload.TYPE, (payload, context) -> {
            DebugLogger.SERVER.entering("ModNetworking", "TeleportAnchorTeleportPayload handler");
            var player = context.player();
            var server = player.level().getServer();
            if (server == null) {
                DebugLogger.SERVER.exiting("ModNetworking", "TeleportAnchorTeleportPayload handler", "server is null");
                return;
            }
            server.execute(() -> {
                if (player.hasDisconnected() || !player.isAlive() || AuthPlayerHelper.shouldBlockActions(player)) return;
                TeleportAnchorManager manager = TeleportAnchorManager.get(server);
                net.minecraft.server.level.ServerPlayer serverPlayer = player;

                // 按坐标查找传送点（不再依赖索引，避免过滤列表与原始列表的索引错位）
                TeleportAnchorData target =
                        manager.findPoint(serverPlayer, payload.pos(), payload.dimension());
                if (target == null) {
                    DebugLogger.SERVER.debug("ModNetworking", "Teleport point not found at " + payload.pos());
                    return;
                }

                if (!TeleportAnchorManager.allowsDimension(serverPlayer.level().dimension(), target.dimension())) {
                    serverPlayer.sendSystemMessage(
                            Component.translatable("message.youzaiworldcore.teleport_anchor.pool_mismatch"));
                    return;
                }

                long gameTime = serverPlayer.level().getGameTime();
                if (!manager.canTeleport(serverPlayer, gameTime)) {
                    int remaining = manager.getRemainingCooldownSeconds(serverPlayer, gameTime);
                    serverPlayer.sendSystemMessage(
                            Component.translatable("message.youzaiworldcore.teleport_anchor.cooldown", remaining));
                    DebugLogger.SERVER.debug("ModNetworking", "Player on cooldown: " + remaining + "s remaining");
                    return;
                }

                // 经验等级消耗：同维度 1 级，跨维度 2 级；创造模式免费
                // 仅传送锚点方块 / 传送石入口需要经验，传送卷轴一次性使用故免经验
                TeleportAnchorManager.TeleportOpenerSource source = manager.getTeleportSourceMark(serverPlayer);
                EntryType entryType = source != null ? source.type() : EntryType.ANCHOR;
                InteractionHand entryHand = source != null ? source.hand() : null;
                boolean isScrollEntry = entryType == EntryType.SCROLL;
                boolean itemEntry = source != null;

                boolean isCreative = serverPlayer.getAbilities().instabuild;
                int cost = target.dimension().equals(serverPlayer.level().dimension()) ? 1 : 2;
                if (!isScrollEntry && !isCreative && serverPlayer.experienceLevel < cost) {
                    serverPlayer.sendSystemMessage(
                            Component.translatable("message.youzaiworldcore.teleport_anchor.no_xp", cost));
                    DebugLogger.SERVER.debug("ModNetworking", "Player lacks XP: needs " + cost + " but has " + serverPlayer.experienceLevel);
                    return;
                }

                // ===== 传送物品入口结算（耐久 / 卷轴均在传送真正成功时扣，避免先扣后拒） =====
                ItemStack itemStack = null;
                InteractionHand itemHand = null;
                int durabilityCost = 0;
                if (itemEntry && !isCreative && entryHand != null) {
                    itemStack = serverPlayer.getItemInHand(entryHand);
                    var entryItem = itemStack.getItem();
                    if (entryType == EntryType.STONE && !(entryItem instanceof TeleportStoneItem)) {
                        // 兜底：玩家在开着界面时换了手，另一只手再找一次传送石
                        InteractionHand otherHand = entryHand == InteractionHand.MAIN_HAND
                                ? InteractionHand.OFF_HAND
                                : InteractionHand.MAIN_HAND;
                        ItemStack alternative = serverPlayer.getItemInHand(otherHand);
                        if (alternative.getItem() instanceof TeleportStoneItem) {
                            itemStack = alternative;
                            itemHand = otherHand;
                        } else {
                            // 传送石已不在手上：拒绝传送，避免丢弃传送石白嫖免耐久传送
                            serverPlayer.sendSystemMessage(
                                    Component.translatable("message.youzaiworldcore.teleport_stone.not_held"));
                            DebugLogger.SERVER.debug("ModNetworking", "Teleport stone no longer held, teleport cancelled");
                            return;
                        }
                    } else if (entryType == EntryType.SCROLL && !(entryItem instanceof WarpScrollItem)) {
                        InteractionHand otherHand = entryHand == InteractionHand.MAIN_HAND
                                ? InteractionHand.OFF_HAND
                                : InteractionHand.MAIN_HAND;
                        ItemStack alternative = serverPlayer.getItemInHand(otherHand);
                        if (alternative.getItem() instanceof WarpScrollItem) {
                            itemStack = alternative;
                            itemHand = otherHand;
                        } else {
                            serverPlayer.sendSystemMessage(
                                    Component.translatable("message.youzaiworldcore.warp_scroll.not_held"));
                            DebugLogger.SERVER.debug("ModNetworking", "Warp scroll no longer held, teleport cancelled");
                            return;
                        }
                    } else {
                        itemHand = entryHand;
                    }

                    // 传送石：按距离计算耐久消耗并校验
                    if (entryType == EntryType.STONE) {
                        durabilityCost = TeleportStoneItem.computeDurabilityCost(serverPlayer, target);
                        int remainingDurability = itemStack.getMaxDamage() - itemStack.getDamageValue();
                        if (remainingDurability < durabilityCost) {
                            serverPlayer.sendSystemMessage(
                                    Component.translatable("message.youzaiworldcore.teleport_stone.no_durability",
                                            durabilityCost, remainingDurability));
                            DebugLogger.SERVER.debug("ModNetworking", "Teleport stone durability insufficient: needs "
                                    + durabilityCost + " but has " + remainingDurability);
                            return;
                        }
                    } else if (entryType == EntryType.SCROLL) {
                        // 卷轴：始终消耗 1 张（叠堆减 1，耗尽则该组物品销毁），不涉及耐久
                        if (itemStack.getCount() < WarpScrollItem.SCROLL_CONSUME_AMOUNT) {
                            serverPlayer.sendSystemMessage(
                                    Component.translatable("message.youzaiworldcore.warp_scroll.not_held"));
                            DebugLogger.SERVER.debug("ModNetworking", "Warp scroll count insufficient, teleport cancelled");
                            return;
                        }
                    }
                }

                if (itemStack != null && serverPlayer.getCooldowns().isOnCooldown(itemStack)) {
                    return;
                }
                ItemStack payment = itemStack;
                ItemStack cooldownItem = payment == null ? null : payment.copy();
                InteractionHand paymentHand = itemHand;
                int damage = durabilityCost;
                if (!manager.teleportToPoint(serverPlayer, target, () -> {
                    if (!isScrollEntry && !isCreative) {
                        serverPlayer.giveExperienceLevels(-cost);
                    }
                    if (payment != null && paymentHand != null) {
                        if (entryType == EntryType.STONE) {
                            payment.hurtAndBreak(damage, serverPlayer, paymentHand);
                        } else if (entryType == EntryType.SCROLL) {
                            payment.shrink(WarpScrollItem.SCROLL_CONSUME_AMOUNT);
                        }
                    }
                })) {
                    serverPlayer.sendSystemMessage(
                            Component.translatable("message.youzaiworldcore.teleport_anchor.invalid"));
                    return;
                }

                manager.markListOpenedByAnchor(serverPlayer);
                manager.recordTeleport(serverPlayer, gameTime);
                if (cooldownItem != null) {
                    serverPlayer.getCooldowns().addCooldown(cooldownItem, entryType == EntryType.STONE
                            ? TeleportStoneItem.COOLDOWN_TICKS : WarpScrollItem.COOLDOWN_TICKS);
                }
                DebugLogger.SERVER.debug("ModNetworking", "Teleported player to " + target.pos() + " in " + target.dimension().identifier());
            });
            DebugLogger.SERVER.exiting("ModNetworking", "TeleportAnchorTeleportPayload handler");
        });

        // ===== 传送锚点删除处理器 =====
        ServerPlayNetworking.registerGlobalReceiver(TeleportAnchorDeletePayload.TYPE, (payload, context) -> {
            var player = context.player();
            var server = player.level().getServer();
            if (server != null) {
                server.execute(() -> {
                    TeleportAnchorManager manager = TeleportAnchorManager.get(server);
                    manager.removePointByPos(player, payload.pos(), payload.dimension());
                });
            }
        });

        // ===== 大字牌文本提交处理器 =====
        // 客户端只能「请求」写入，是否放行完全由这里判定：
        // 方块仍是大字牌 → 未涂蜡 → 该玩家确实是本次被授权的编辑者（含 8 格距离校验）
        // → 文本符合 LargeSignTextRules。任一条不满足即静默丢弃。
        ServerPlayNetworking.registerGlobalReceiver(LargeSignSetTextPayload.TYPE, (payload, context) -> {
            var player = context.player();
            var server = player.level().getServer();
            if (server == null) {
                return;
            }
            server.execute(() -> {
                BlockPos pos = payload.pos();
                String text = payload.text();

                if (!LargeSignTextRules.isValid(text)) return;
                LevelChunk chunk = editableChunk(player, pos);
                if (chunk == null || !(chunk.getBlockEntity(pos) instanceof LargeSignBlockEntity sign)
                        || !sign.mayEdit(player)) {
                    return;
                }

                sign.setText(text);
                // 一次授权只用一次，提交后立即失效
                sign.setAllowedPlayerEditor(null);
                DebugLogger.SERVER.debug("ModNetworking", "玩家 {} 写入大字牌文本：pos={}, text={}", player.getName().getString(), pos.toShortString(), text);
            });
        });

        // ===== 无线红石频道提交处理器 =====
        // 客户端只能「请求」写入，是否放行完全由这里判定：
        // 目标仍是无线红石元件 → 该玩家确实是本次被授权的设置者（含 8 格距离校验）
        // → 频道号在合法区间内。任一条不满足即静默丢弃。
        ServerPlayNetworking.registerGlobalReceiver(WirelessRedstoneSetChannelPayload.TYPE, (payload, context) -> {
            var player = context.player();
            var server = player.level().getServer();
            if (server == null) {
                return;
            }
            server.execute(() -> {
                BlockPos pos = payload.pos();
                int channel = payload.channel();

                if (!WirelessRedstoneChannel.isValid(channel)) return;
                LevelChunk chunk = editableChunk(player, pos);
                if (chunk == null || !(chunk.getBlockEntity(pos) instanceof WirelessRedstoneBlockEntity component)
                        || !component.mayEdit(player)) {
                    return;
                }

                component.setChannel(channel);
                // 一次授权只用一次，提交后立即失效
                component.setAllowedPlayerEditor(null);
                DebugLogger.SERVER.debug("ModNetworking", "玩家 {} 设置无线红石{}频道：pos={}, channel={}", player.getName().getString(), component.isTransmitter() ? "发射器" : "接收器", pos.toShortString(), channel);
            });
        });

        // ===== 传送锚点重命名处理器 =====
        ServerPlayNetworking.registerGlobalReceiver(TeleportAnchorRenamePayload.TYPE, (payload, context) -> {
            var player = context.player();
            var server = player.level().getServer();
            if (server != null) {
                server.execute(() -> {
                    TeleportAnchorManager manager = TeleportAnchorManager.get(server);
                    manager.renamePointByPos(player,
                            payload.pos(), payload.dimension(), payload.newName());
                });
            }
        });

        // ===== 传送锚点激活处理器（玩家从命名界面确认后） =====
        ServerPlayNetworking.registerGlobalReceiver(TeleportAnchorActivatePayload.TYPE, (payload, context) -> {
            var player = context.player();
            var server = player.level().getServer();
            if (server == null) return;
            server.execute(() -> {
                BlockPos pos = payload.pos();
                var level = player.level();
                if (!level.dimension().equals(payload.dimension())) return;
                LevelChunk chunk = editableChunk(player, pos);
                if (chunk == null) return;
                BlockState state = chunk.getBlockState(pos);
                if (!(state.getBlock() instanceof TeleportAnchorBlock)
                        || !(chunk.getBlockEntity(pos) instanceof TeleportAnchorBlockEntity anchorBE)) return;

                UUID playerUuid = player.getUUID();
                if (anchorBE.isActivatedBy(playerUuid)) return;

                boolean wasEmpty = anchorBE.addActivator(playerUuid);
                if (wasEmpty) {
                    level.setBlock(pos, state.setValue(TeleportAnchorBlock.ACTIVE, true),
                            Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }

                {
                    var particle = net.minecraft.core.particles.ParticleTypes.END_ROD;
                    var pkt = new net.minecraft.network.protocol.game.ClientboundLevelParticlesPacket(
                            particle, false, false,
                            pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                            0.6f, 0.6f, 0.6f, 0.08f, 40
                    );
                    player.connection.send(pkt);
                }

                // 音效（在锚点位置播放，激活者能听见）
                level.playSound(null, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5,
                        net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP,
                        net.minecraft.sounds.SoundSource.PLAYERS, 1.0f, 1.0f);

                // 添加到玩家传送列表（附加维度池标识）
                TeleportAnchorManager manager = TeleportAnchorManager.get(server);
                String finalName = payload.name().isEmpty()
                        ? Component.translatable("screen.youzaiworldcore.teleport_anchor_name.default").getString()
                        : payload.name();
                String poolId = top.csituka.youzaiworldcore.dimensionalinventories.DimensionPoolSettings
                        .getPoolByDimension(level.dimension().identifier().toString())
                        .map(p -> p.id())
                        .orElse(null);
                manager.addPointWithName(player, pos, level.dimension(), finalName, poolId);

                player.sendSystemMessage(
                        Component.translatable("message.youzaiworldcore.teleport_anchor.activated")
                );
            });
        });

        // ===== 传送锚点排序处理器 =====
        ServerPlayNetworking.registerGlobalReceiver(TeleportAnchorReorderPayload.TYPE, (payload, context) -> {
            var player = context.player();
            var server = player.level().getServer();
            if (server != null) {
                server.execute(() -> {
                    TeleportAnchorManager manager = TeleportAnchorManager.get(server);
                    manager.movePoint(player,
                            payload.fromIndex(), payload.toIndex());
                });
            }
        });

        ServerPlayNetworking.registerGlobalReceiver(PlayerSettingsRequestPayload.ID, (payload, context) ->
                context.server().execute(() -> handlePlayerSettings(context.player(), payload)));
        DebugLogger.SERVER.debug("ModNetworking", "已注册玩家个人设置接收器");

        // ===== 双开门功能切换 / 查询处理器 =====
        ServerPlayNetworking.registerGlobalReceiver(DoubleDoorsTogglePayload.ID, (payload, context) -> {
            DebugLogger.SERVER.entering("ModNetworking", "DoubleDoorsTogglePayload handler");
            var player = context.player();
            var server = player.level().getServer();
            if (server == null) {
                DebugLogger.SERVER.exiting("ModNetworking", "DoubleDoorsTogglePayload handler", "server is null");
                return;
            }
            server.execute(() -> {
                UUID uuid = player.getUUID();
                Boolean enabled = payload.enabled();
                if (enabled != null) {
                    DoubleDoorsState.setEnabled(uuid, enabled);
                }
                boolean cur = DoubleDoorsState.isEnabled(uuid);
                if (enabled != null) {
                    player.sendSystemMessage(Component.translatable(
                            enabled
                                    ? "youzaiworldcore.message.command.function.double_doors.set_enabled"
                                    : "youzaiworldcore.message.command.function.double_doors.set_disabled",
                            player.getName().getString()));
                } else {
                    // 查询反馈（区分默认启用 / 显式启用 / 已禁用）
                    player.sendSystemMessage(Component.translatable(
                            DoubleDoorsState.isExplicitlySet(uuid)
                                    ? "youzaiworldcore.message.command.function.double_doors.query_enabled"
                                    : (cur
                                            ? "youzaiworldcore.message.command.function.double_doors.query_default"
                                            : "youzaiworldcore.message.command.function.double_doors.query_disabled")));
                }
            });
            DebugLogger.SERVER.exiting("ModNetworking", "DoubleDoorsTogglePayload handler");
        });

        // ===== 隐身功能切换处理器 =====
        ServerPlayNetworking.registerGlobalReceiver(InvisibilityPayload.ID, (payload, context) -> {
            DebugLogger.SERVER.entering("ModNetworking", "InvisibilityPayload handler");
            var player = context.player();
            var server = player.level().getServer();
            if (server == null) {
                DebugLogger.SERVER.exiting("ModNetworking", "InvisibilityPayload handler", "server is null");
                return;
            }
            server.execute(() -> {
                if (player.hasDisconnected()) return;
                Boolean enabled = payload.enabled();
                // 本人关闭隐身始终允许，防止模式或权限变化后无法清理。
                if (!Boolean.FALSE.equals(enabled) && !InvisibilityManager.hasPermission(player)
                        && !(enabled == null && InvisibilityManager.isInvisible(player))) {
                    player.sendSystemMessage(Component.literal("§c你没有权限使用隐身功能"));
                    DebugLogger.SERVER.exiting("ModNetworking", "InvisibilityPayload handler", "no permission");
                    return;
                }
                if (enabled == null) {
                    boolean cur = InvisibilityManager.isInvisible(player);
                    player.sendSystemMessage(Component.translatable(
                            cur
                                    ? "youzaiworldcore.message.command.function.invisibility.query_enabled"
                                    : "youzaiworldcore.message.command.function.invisibility.query_disabled"));
                    return;
                }
                if (enabled && top.csituka.youzaiworldcore.account.util.AuthPlayerHelper.shouldBlockActions(player)) {
                    player.sendSystemMessage(Component.literal("§c请先登录账户再开启隐身功能"));
                    return;
                }
                // 只有开启隐身要求创造模式。
                if (enabled && player.gameMode() != GameType.CREATIVE) {
                    player.sendSystemMessage(Component.literal(
                            "§c只有创造模式才能使用隐身功能（请先切换到创造模式）"));
                    DebugLogger.SERVER.exiting("ModNetworking", "InvisibilityPayload handler", "not creative");
                    return;
                }
                if (enabled) {
                    DebugLogger.SERVER.branch("ModNetworking", "InvisibilityPayload", true, "enabling");
                    InvisibilityManager.enable(player);
                } else {
                    DebugLogger.SERVER.branch("ModNetworking", "InvisibilityPayload", false, "disabling");
                    InvisibilityManager.disable(player);
                }
                player.sendSystemMessage(Component.translatable(enabled
                        ? "youzaiworldcore.message.command.function.invisibility.set_enabled"
                        : "youzaiworldcore.message.command.function.invisibility.set_disabled"));
            });
            DebugLogger.SERVER.exiting("ModNetworking", "InvisibilityPayload handler");
        });

        // ===== 属性加点 C2S 处理器 =====
        ServerPlayNetworking.registerGlobalReceiver(AttributeUpgradePayload.TYPE, (payload, context) -> {
            var player = context.player();
            var server = player.level().getServer();
            if (server == null) return;
            server.execute(() -> {
                if (player.hasDisconnected()) return;
                boolean success = !top.csituka.youzaiworldcore.account.util.AuthPlayerHelper.shouldBlockActions(player)
                        && (payload.downgrade()
                        ? AttributeManager.handleDowngrade(player, payload.attributeKey())
                        : AttributeManager.handleUpgrade(player, payload.attributeKey()));
                if (!success) AttributeManager.syncToClient(player);
                ServerPlayNetworking.send(player, new AttributeUpgradeResultPayload(payload.requestId(), success));
            });
        });

        ServerPlayNetworking.registerGlobalReceiver(PetMenuRequestPayload.ID, (payload, context) -> {
            var player = context.player(); var server = player.level().getServer();
            if (server != null) server.execute(() -> top.csituka.youzaiworldcore.pet.PetMenuHandler.handle(player, payload));
        });

        // ===== 宠物管理命令 C2S 转发处理器 =====
        ServerPlayNetworking.registerGlobalReceiver(PetCommandPayload.ID, (payload, context) -> {
            var player = context.player();
            DebugLogger.SERVER.entering("ModNetworking", "PetCommandPayload handler", "args=" + payload.args());
            var server = player.level().getServer();
            if (server == null) {
                DebugLogger.SERVER.exiting("ModNetworking", "PetCommandPayload handler", "server is null");
                return;
            }
            server.execute(() -> {
                try {
                    String fullCommand = "yzwc pet " + payload.args();
                    DebugLogger.SERVER.debug("ModNetworking", "执行宠物命令: /{}", fullCommand);
                    server.getCommands().performPrefixedCommand(player.createCommandSourceStack(), fullCommand);
                } catch (Exception e) {
                    DebugLogger.SERVER.error("ModNetworking", "执行宠物命令失败: {}", e.getMessage());
                }
            });
            DebugLogger.SERVER.exiting("ModNetworking", "PetCommandPayload handler");
        });

        // ===== AFK 客户端心跳处理器（服务端权威：更新客户端通道活动时间） =====
        ServerPlayNetworking.registerGlobalReceiver(AfkHeartbeatPayload.ID, (payload, context) -> {
            var player = context.player();
            DebugLogger.SERVER.trace("ModNetworking", "AfkHeartbeatPayload handler: player={}, idleTicks={}", player.getName().getString(), payload.idleTicks());
            var server = player.level().getServer();
            if (server == null) {
                return;
            }
            // Fabric PlayPayloadHandler 已在服务端主线程。再次 execute 会把本次
            // 输入序号排到后续命令执行之后，导致 /yzwc afk 被自己的心跳取消。
            AfkManager.onHeartbeat(player, server.getTickCount(), payload.idleTicks(), payload.inputSequence());
        });
        DebugLogger.SERVER.debug("ModNetworking", "Registered receiver: AfkHeartbeatPayload");

        // ===== YZUI 生存物品栏左键拖拽收集（服务端权威操作） =====
        ServerPlayNetworking.registerGlobalReceiver(InventoryCollectPayload.ID, (payload, context) -> {
            var player = context.player();
            var server = player.level().getServer();
            if (server == null) {
                return;
            }
            server.execute(() -> {
                var menu = player.containerMenu;
                boolean validMenu = menu == player.inventoryMenu
                        && menu.containerId == payload.containerId()
                        && !player.hasInfiniteMaterials();
                if (!validMenu || payload.slotIndex() < 0 || payload.slotIndex() >= menu.slots.size()) {
                    DebugLogger.SERVER.debug("InventoryCollect", "拒绝无效收集请求：container={}, slot={}", payload.containerId(), payload.slotIndex());
                    menu.broadcastFullState();
                    return;
                }

                var slot = menu.getSlot(payload.slotIndex());
                ItemStack carried = menu.getCarried();
                ItemStack slotStack = slot.getItem();
                int capacity = carried.isEmpty() ? 0 : carried.getMaxStackSize() - carried.getCount();
                if (!slot.isActive() || !slot.mayPickup(player) || slotStack.isEmpty() || capacity <= 0
                        || !ItemStack.isSameItemSameComponents(carried, slotStack)) {
                    DebugLogger.SERVER.debug("InventoryCollect", "忽略不满足条件的收集请求：slot={}", payload.slotIndex());
                    menu.broadcastFullState();
                    return;
                }

                int requested = Math.min(capacity, slotStack.getCount());
                ItemStack taken = slot.safeTake(requested, requested, player);
                if (taken.isEmpty() || !ItemStack.isSameItemSameComponents(carried, taken)) {
                    DebugLogger.SERVER.debug("InventoryCollect", "槽位拒绝取出物品：slot={}", payload.slotIndex());
                    menu.broadcastFullState();
                    return;
                }

                ItemStack updatedCarried = carried.copy();
                updatedCarried.grow(taken.getCount());
                menu.setCarried(updatedCarried);
                menu.broadcastChanges();
                DebugLogger.SERVER.debug("InventoryCollect", "已从 slot {} 收集 {} 个 {}", payload.slotIndex(), taken.getCount(), taken.getHoverName().getString());
            });
        });
        DebugLogger.SERVER.debug("ModNetworking", "Registered receiver: InventoryCollectPayload");

        // ===== Trinkets 饰品槽交互处理器（服务端权威操作） =====
        ServerPlayNetworking.registerGlobalReceiver(TrinketInteractPayload.ID, (payload, context) -> {
            DebugLogger.SERVER.entering("ModNetworking", "TrinketInteractPayload handler");
            var player = context.player();
            var server = player.level().getServer();
            if (server == null) {
                DebugLogger.SERVER.exiting("ModNetworking", "TrinketInteractPayload handler", "server is null");
                return;
            }
            server.execute(() -> {
                try {
                    eu.pb4.trinkets.api.TrinketAttachment attachment = eu.pb4.trinkets.api.TrinketsApi.getAttachment(player);
                    if (attachment == null) {
                        DebugLogger.SERVER.warn("ModNetworking", "TrinketAttachment is null for player {}", player.getName().getString());
                        return;
                    }
                    eu.pb4.trinkets.api.TrinketInventory inv = attachment.getInventories().get(payload.groupKey());
                    if (inv == null) {
                        DebugLogger.SERVER.warn("ModNetworking", "TrinketInventory '{}' not found", payload.groupKey());
                        return;
                    }
                    eu.pb4.trinkets.api.TrinketSlotAccess access = inv.getSlotAccess(payload.slotIndex());
                    if (access == null) {
                        DebugLogger.SERVER.warn("ModNetworking", "TrinketSlotAccess at {}[{}] not found", payload.groupKey(), payload.slotIndex());
                        return;
                    }

                    net.minecraft.world.item.ItemStack carried = player.containerMenu.getCarried();
                    net.minecraft.world.item.ItemStack reported = payload.cursor() != null ? payload.cursor() : net.minecraft.world.item.ItemStack.EMPTY;
                    // 生存模式不得信任客户端上报的任意 ItemStack；只有创造模式允许把本地创造栏
                    // 生成的虚拟光标物品作为兜底。标准生存物品栏点击会先同步服务端 carried。
                    boolean creativeCursor = player.hasInfiniteMaterials();
                    net.minecraft.world.item.ItemStack cursor = creativeCursor ? reported : carried;
                    net.minecraft.world.item.ItemStack slotStack = access.get();

                    DebugLogger.SERVER.debug("ModNetworking", "TrinketReq group={}[{}] action={} serverCarried={} cursor={}({}) slot={}", payload.groupKey(), payload.slotIndex(), payload.action(), carried.isEmpty() ? "empty" : carried.getHoverName().getString(), cursor.isEmpty() ? "empty" : cursor.getHoverName().getString(), cursor.getCount(), slotStack.isEmpty() ? "empty" : slotStack.getHoverName().getString());

                    switch (payload.action()) {
                        case TrinketInteractPayload.ACTION_PLACE:
                            if (cursor.isEmpty()) {
                                DebugLogger.SERVER.debug("ModNetworking", "PLACE skipped: no item to place (serverCarried empty, clientCursor empty)");
                                break;
                            }
                            if (!slotStack.isEmpty()) {
                                DebugLogger.SERVER.debug("ModNetworking", "PLACE rejected: slot {}[{}] is not empty", payload.groupKey(), payload.slotIndex());
                                break;
                            }
                            if (!access.slotType().validatorCheck(cursor, access, player)) {
                                DebugLogger.SERVER.debug("ModNetworking", "Validator rejected {} -> {}[{}]", cursor.getHoverName().getString(), payload.groupKey(), payload.slotIndex());
                                break;
                            }
                            int placeCount = Math.min(cursor.getCount(), access.maxStackSize(cursor));
                            if (placeCount <= 0) {
                                DebugLogger.SERVER.debug("ModNetworking", "PLACE rejected: slot {}[{}] has no capacity", payload.groupKey(), payload.slotIndex());
                                break;
                            }
                            net.minecraft.world.item.ItemStack placed = cursor.copyWithCount(placeCount);
                            if (!access.set(placed)) {
                                DebugLogger.SERVER.debug("ModNetworking", "PLACE rejected by slot access: {}[{}]", payload.groupKey(), payload.slotIndex());
                                break;
                            }
                            inv.setChanged();
                            TrinketUtilities.callTrinketEquipmentChange(slotStack, placed, access, player);
                            CriteriaTriggers.INVENTORY_CHANGED.trigger(player, player.getInventory(), placed);
                            net.minecraft.world.item.ItemStack remainder = cursor.copy();
                            remainder.shrink(placeCount);
                            player.containerMenu.setCarried(creativeCursor || remainder.isEmpty()
                                    ? net.minecraft.world.item.ItemStack.EMPTY : remainder);
                            DebugLogger.SERVER.debug("ModNetworking", "Trinket PLACE: {} x{} -> {}[{}], remainder={}", placed.getHoverName().getString(), placed.getCount(), payload.groupKey(), payload.slotIndex(), remainder.getCount());
                            break;
                        case TrinketInteractPayload.ACTION_TAKE:
                            if (slotStack.isEmpty()) {
                                DebugLogger.SERVER.debug("ModNetworking", "TAKE skipped: slot {}[{}] is empty", payload.groupKey(), payload.slotIndex());
                                break;
                            }
                            player.containerMenu.setCarried(creativeCursor
                                    ? net.minecraft.world.item.ItemStack.EMPTY : slotStack.copy());
                            access.set(net.minecraft.world.item.ItemStack.EMPTY);
                            inv.setChanged();
                            TrinketUtilities.callTrinketEquipmentChange(slotStack, net.minecraft.world.item.ItemStack.EMPTY, access, player);
                            DebugLogger.SERVER.debug("ModNetworking", "Trinket TAKE: {}[{}] -> cursor", payload.groupKey(), payload.slotIndex());
                            break;
                        case TrinketInteractPayload.ACTION_SWAP:
                            if (cursor.isEmpty()) {
                                DebugLogger.SERVER.debug("ModNetworking", "SWAP skipped: no item to swap (serverCarried empty, clientCursor empty)");
                                break;
                            }
                            if (!access.slotType().validatorCheck(cursor, access, player)) {
                                DebugLogger.SERVER.debug("ModNetworking", "Validator rejected {} -> {}[{}] (SWAP)", cursor.getHoverName().getString(), payload.groupKey(), payload.slotIndex());
                                break;
                            }
                            if (cursor.getCount() > access.maxStackSize(cursor)) {
                                DebugLogger.SERVER.debug("ModNetworking", "SWAP rejected: {} x{} exceeds slot limit {}", cursor.getHoverName().getString(), cursor.getCount(), access.maxStackSize(cursor));
                                break;
                            }
                            if (!access.set(cursor.copy())) {
                                DebugLogger.SERVER.debug("ModNetworking", "SWAP rejected by slot access: {}[{}]", payload.groupKey(), payload.slotIndex());
                                break;
                            }
                            player.containerMenu.setCarried(creativeCursor
                                    ? net.minecraft.world.item.ItemStack.EMPTY : slotStack.copy());
                            inv.setChanged();
                            TrinketUtilities.callTrinketEquipmentChange(slotStack, cursor, access, player);
                            CriteriaTriggers.INVENTORY_CHANGED.trigger(player, player.getInventory(), cursor);
                            DebugLogger.SERVER.debug("ModNetworking", "Trinket SWAP: cursor <-> {}[{}]", payload.groupKey(), payload.slotIndex());
                            break;
                        case TrinketInteractPayload.ACTION_QUICK_MOVE:
                            // 快捷移动：饰品槽物品 → 主物品栏/快捷栏（玩家背包 0-35）。
                            // 手动转移不依赖菜单类型（CreativeModeMenu 无 Trinkets 注入槽，
                            // 不能用标准 QUICK_MOVE 点击）；物品栏由 menu 广播同步，
                            // 饰品槽由 Trinkets 的 tick 级脏检查自动 SYNC_INVENTORY 同步。
                            if (slotStack.isEmpty()) {
                                DebugLogger.SERVER.debug("ModNetworking", "QUICK_MOVE skipped: slot {}[{}] is empty", payload.groupKey(), payload.slotIndex());
                                break;
                            }
                            {
                                net.minecraft.world.item.ItemStack toMove = slotStack.copy();
                                net.minecraft.world.entity.player.Inventory playerInv = player.getInventory();
                                for (int i = 0; i < playerInv.getContainerSize(); i++) {
                                    net.minecraft.world.item.ItemStack existing = playerInv.getItem(i);
                                    if (existing.isEmpty()) {
                                        playerInv.setItem(i, toMove);
                                        toMove = net.minecraft.world.item.ItemStack.EMPTY;
                                        break;
                                    } else if (net.minecraft.world.item.ItemStack.isSameItemSameComponents(existing, toMove)
                                            && existing.getCount() < existing.getMaxStackSize()) {
                                        int space = existing.getMaxStackSize() - existing.getCount();
                                        int take = Math.min(space, toMove.getCount());
                                        existing.grow(take);
                                        toMove.shrink(take);
                                        if (toMove.isEmpty()) {
                                            break;
                                        }
                                    }
                                }
                                if (toMove.isEmpty()) {
                                    access.set(net.minecraft.world.item.ItemStack.EMPTY);
                                    inv.setChanged();
                                    TrinketUtilities.callTrinketEquipmentChange(slotStack, net.minecraft.world.item.ItemStack.EMPTY, access, player);
                                    DebugLogger.SERVER.debug("ModNetworking", "Trinket QUICK_MOVE: {} -> {}[{}] -> inventory", slotStack.getHoverName().getString(), payload.groupKey(), payload.slotIndex());
                                } else {
                                    access.set(toMove);
                                    inv.setChanged();
                                    TrinketUtilities.callTrinketEquipmentChange(slotStack, toMove, access, player);
                                    DebugLogger.SERVER.debug("ModNetworking", "Trinket QUICK_MOVE partial: {} -> {}[{}] (inventory full, {} left)", slotStack.getHoverName().getString(), payload.groupKey(), payload.slotIndex(), toMove.getCount());
                                }
                            }
                            break;
                        default:
                            DebugLogger.SERVER.warn("ModNetworking", "Unknown trinket action: {}", payload.action());
                            break;
                    }
                    player.containerMenu.broadcastChanges();
                } catch (Exception e) {
                    DebugLogger.SERVER.error("ModNetworking", "Trinket interact handler error: {}", e.getMessage());
                }
            });
            DebugLogger.SERVER.exiting("ModNetworking", "TrinketInteractPayload handler");
        });

        // 邮件系统（Mail）—— 服务端接收处理器
        // 邮件正文与每玩家收件箱由 Api 服务端权威保存（见 MailApiClient）。
        // 这里的职责固定为三步：主线程判权限 → 异步调 Api → 回主线程推 S2C。
        // 所有 Api 调用都必须走 mailApi(...)，绝不能在主线程里同步等 HTTP。

        // 1. 打开发布 GUI（纯权限判定，不需要 Api）
        ServerPlayNetworking.registerGlobalReceiver(MailComposeOpenPayload.ID, (payload, context) -> {
            DebugLogger.SERVER.entering("ModNetworking", "MailComposeOpenPayload handler");
            var player = context.player();
            var server = player.level().getServer();
            if (server == null) return;
            server.execute(() -> {
                if (MailPermissionHelper.hasMailPermission(player)) {
                    ServerPlayNetworking.send(player, new OpenMailComposePayload());
                    DebugLogger.SERVER.debug("ModNetworking", "Opened mail compose GUI for {}", player.getScoreboardName());
                } else {
                    player.sendSystemMessage(Component.literal("§c你没有权限发布邮件"));
                }
            });
            DebugLogger.SERVER.exiting("ModNetworking", "MailComposeOpenPayload handler");
        });

        ServerPlayNetworking.registerGlobalReceiver(MailOpenPayload.ID, (payload, context) -> {
            DebugLogger.SERVER.entering("ModNetworking", "MailOpenPayload handler");
            var player = context.player();
            var server = player.level().getServer();
            if (server == null) return;
            server.execute(() -> {
                UUID uuid = player.getUUID();
                mailApi(player, "MailOpenPayload", () -> MailApiClient.fetchInbox(uuid), result -> {
                    if (!result.success()) {
                        ServerPlayNetworking.send(player,
                                MailOpResultPayload.failure(null, mailApiFailure(result.message())));
                        return;
                    }
                    ServerPlayNetworking.send(player, new MailListPayload(result.entries()));
                    MailManager.sendUnread(player, result.unread());
                    DebugLogger.SERVER.debug("ModNetworking", "Sent inbox for {}: {} entries", player.getScoreboardName(), result.entries().size());
                });
            });
            DebugLogger.SERVER.exiting("ModNetworking", "MailOpenPayload handler");
        });

        ServerPlayNetworking.registerGlobalReceiver(MailSentListRequestPayload.ID, (payload, context) -> {
            DebugLogger.SERVER.entering("ModNetworking", "MailSentListRequestPayload handler");
            var player = context.player();
            var server = player.level().getServer();
            if (server == null) return;
            server.execute(() -> {
                if (!MailPermissionHelper.hasMailPermission(player)) {
                    DebugLogger.SERVER.exiting("ModNetworking", "MailSentListRequestPayload handler", "no permission");
                    return;
                }
                mailApi(player, "MailSentListRequestPayload", MailApiClient::fetchSentList, result -> {
                    if (!result.success()) {
                        ServerPlayNetworking.send(player,
                                MailOpResultPayload.failure(null, mailApiFailure(result.message())));
                        return;
                    }
                    ServerPlayNetworking.send(player, new MailSentListPayload(result.summaries()));
                    DebugLogger.SERVER.debug("ModNetworking", "Sent mail sent list for {}: {} entries", player.getScoreboardName(), result.summaries().size());
                });
            });
            DebugLogger.SERVER.exiting("ModNetworking", "MailSentListRequestPayload handler");
        });

        ServerPlayNetworking.registerGlobalReceiver(MailRecallPayload.ID, (payload, context) -> {
            DebugLogger.SERVER.entering("ModNetworking", "MailRecallPayload handler");
            var player = context.player();
            var server = player.level().getServer();
            if (server == null) return;
            server.execute(() -> {
                if (!MailPermissionHelper.hasMailPermission(player)) {
                    DebugLogger.SERVER.exiting("ModNetworking", "MailRecallPayload handler", "no permission");
                    return;
                }
                UUID mailId = payload.mailId();
                mailApi(player, "MailRecallPayload", () -> MailApiClient.recall(mailId), result -> {
                    if (!result.success()) {
                        ServerPlayNetworking.send(player, MailOpResultPayload.failure(mailId,
                                result.message().isBlank() ? "邮件不存在或已撤回" : result.message()));
                        return;
                    }
                    // Api 已删除全部收件箱引用，这里只把移除推给在线接收者
                    for (UUID recipient : result.recipients()) {
                        ServerPlayer online = server.getPlayerList().getPlayer(recipient);
                        if (online != null) {
                            ServerPlayNetworking.send(online, MailUpdatePayload.createRemove(mailId));
                        }
                    }
                    MailManager.refreshUnreadFor(server, result.recipients());
                    ServerPlayNetworking.send(player, MailOpResultPayload.success(mailId, "已撤回"));
                    DebugLogger.SERVER.debug("ModNetworking", "Mail recalled: mailId={}, recipients={}", mailId, result.recipients().size());
                });
            });
            DebugLogger.SERVER.exiting("ModNetworking", "MailRecallPayload handler");
        });

        ServerPlayNetworking.registerGlobalReceiver(MailPurgePayload.ID, (payload, context) -> {
            DebugLogger.SERVER.entering("ModNetworking", "MailPurgePayload handler");
            var player = context.player();
            var server = player.level().getServer();
            if (server == null) return;
            server.execute(() -> {
                if (!MailPermissionHelper.hasMailPermission(player)) {
                    DebugLogger.SERVER.exiting("ModNetworking", "MailPurgePayload handler", "no permission");
                    return;
                }
                boolean keepStarred = MailSettings.get().isKeepStarredAfterExpire();
                mailApi(player, "MailPurgePayload", () -> MailApiClient.purge(keepStarred), result -> {
                    if (!result.success()) {
                        ServerPlayNetworking.send(player,
                                MailOpResultPayload.failure(null, mailApiFailure(result.message())));
                        return;
                    }
                    MailManager.refreshUnreadFor(server, result.affected());
                    ServerPlayNetworking.send(player, MailOpResultPayload.success(null, "已清理过期邮件"));
                    DebugLogger.SERVER.debug("ModNetworking", "Mail purge by {}: removed={}", player.getScoreboardName(), result.removed());
                });
            });
            DebugLogger.SERVER.exiting("ModNetworking", "MailPurgePayload handler");
        });

        ServerPlayNetworking.registerGlobalReceiver(MailListRequestPayload.ID, (payload, context) -> {
            DebugLogger.SERVER.entering("ModNetworking", "MailListRequestPayload handler");
            var player = context.player();
            var server = player.level().getServer();
            if (server == null) return;
            server.execute(() -> {
                if (!MailPermissionHelper.hasMailPermission(player)) {
                    DebugLogger.SERVER.exiting("ModNetworking", "MailListRequestPayload handler", "no permission");
                    return;
                }
                String targetName = payload.targetPlayer();
                UUID targetUuid;
                if (targetName.isEmpty()) {
                    targetUuid = player.getUUID();
                } else {
                    targetUuid = accountUuid(AccountDataStorage.get(targetName));
                    if (targetUuid == null) {
                        ServerPlayNetworking.send(player, MailOpResultPayload.failure(null, "找不到玩家: " + targetName));
                        DebugLogger.SERVER.exiting("ModNetworking", "MailListRequestPayload handler", "player not found");
                        return;
                    }
                }
                mailApi(player, "MailListRequestPayload", () -> MailApiClient.fetchInbox(targetUuid), result -> {
                    if (!result.success()) {
                        ServerPlayNetworking.send(player,
                                MailOpResultPayload.failure(null, mailApiFailure(result.message())));
                        return;
                    }
                    ServerPlayNetworking.send(player, new MailListPayload(result.entries()));
                    DebugLogger.SERVER.debug("ModNetworking", "Sent inbox for target {}: {} entries", targetName.isEmpty() ? "self" : targetName, result.entries().size());
                });
            });
            DebugLogger.SERVER.exiting("ModNetworking", "MailListRequestPayload handler");
        });

        ServerPlayNetworking.registerGlobalReceiver(MailFetchPayload.ID, (payload, context) -> {
            DebugLogger.SERVER.entering("ModNetworking", "MailFetchPayload handler");
            var player = context.player();
            var server = player.level().getServer();
            if (server == null) return;
            server.execute(() -> {
                if (!MailPermissionHelper.hasMailPermission(player)) {
                    DebugLogger.SERVER.exiting("ModNetworking", "MailFetchPayload handler", "no permission");
                    return;
                }
                UUID mailId = payload.mailId();
                UUID viewer = player.getUUID();
                mailApi(player, "MailFetchPayload", () -> {
                    MailApiClient.DetailResult detail = MailApiClient.fetchDetail(mailId, viewer);
                    // 有附件且无人领取时，编辑期间必须先隐藏，避免接收者看到半成品
                    if (detail.success() && detail.canEdit() && detail.needHidden()) {
                        return new MailEditPrefill(detail, MailApiClient.setHidden(mailId, true));
                    }
                    return new MailEditPrefill(detail, null);
                }, prefill -> {
                    MailApiClient.DetailResult detail = prefill.detail();
                    if (!detail.success() || detail.mail() == null) {
                        ServerPlayNetworking.send(player, MailOpResultPayload.failure(mailId,
                                detail.statusCode() == 404 ? "邮件不存在" : mailApiFailure(detail.message())));
                        DebugLogger.SERVER.exiting("ModNetworking", "MailFetchPayload handler", "mail not found");
                        return;
                    }
                    Mail mail = detail.mail();
                    MailApiClient.HiddenResult hidden = prefill.hidden();
                    if (hidden != null && hidden.success()) {
                        mail.setHidden(true);
                        for (UUID recipient : hidden.recipients()) {
                            ServerPlayer online = server.getPlayerList().getPlayer(recipient);
                            if (online != null) {
                                ServerPlayNetworking.send(online, MailUpdatePayload.createRemove(mailId));
                            }
                        }
                    }
                    MailRef ref = detail.ref() != null ? detail.ref() : new MailRef(mailId);
                    ServerPlayNetworking.send(player, MailUpdatePayload.createEditPrefill(ref, mail, detail.canEdit()));
                    DebugLogger.SERVER.debug("ModNetworking", "Fetched mail {} for edit (canEdit={})", mailId, detail.canEdit());
                });
            });
            DebugLogger.SERVER.exiting("ModNetworking", "MailFetchPayload handler");
        });

        // 8. 邮件操作（OPEN/READ/STAR/UNSTAR/CLAIM/DELETE）
        ServerPlayNetworking.registerGlobalReceiver(MailActionPayload.ID, (payload, context) -> {
            DebugLogger.SERVER.entering("ModNetworking", "MailActionPayload handler", "action=" + payload.action());
            var player = context.player();
            var server = player.level().getServer();
            if (server == null) return;
            server.execute(() -> {
                UUID mailId = payload.mailId();
                switch (payload.action()) {
                    case MailActionPayload.ACTION_OPEN, MailActionPayload.ACTION_READ ->
                        mailStateAction(player, mailId, "read", false);
                    case MailActionPayload.ACTION_STAR -> mailStateAction(player, mailId, "star", false);
                    case MailActionPayload.ACTION_UNSTAR -> mailStateAction(player, mailId, "unstar", false);
                    case MailActionPayload.ACTION_DELETE -> mailStateAction(player, mailId, "delete", true);
                    case MailActionPayload.ACTION_CLAIM -> mailClaim(player, mailId);
                    default -> DebugLogger.SERVER.warn("ModNetworking", "未知邮件操作: {}", payload.action());
                }
            });
            DebugLogger.SERVER.exiting("ModNetworking", "MailActionPayload handler");
        });

        ServerPlayNetworking.registerGlobalReceiver(MailAdminSendPayload.ID, (payload, context) -> {
            DebugLogger.SERVER.entering("ModNetworking", "MailAdminSendPayload handler", "title=" + payload.title());
            var player = context.player();
            var server = player.level().getServer();
            if (server == null) return;
            server.execute(() -> {
                if (!MailPermissionHelper.hasMailPermission(player)) {
                    ServerPlayNetworking.send(player, MailOpResultPayload.failure(null, "没有权限"));
                    DebugLogger.SERVER.exiting("ModNetworking", "MailAdminSendPayload handler", "no permission");
                    return;
                }
                if (payload.targets().isEmpty()) {
                    ServerPlayNetworking.send(player, MailOpResultPayload.failure(null, "请至少选择一个接收范围"));
                    DebugLogger.SERVER.exiting("ModNetworking", "MailAdminSendPayload handler", "no targets");
                    return;
                }
                if (payload.title().isEmpty()) {
                    ServerPlayNetworking.send(player, MailOpResultPayload.failure(null, "主题不能为空"));
                    DebugLogger.SERVER.exiting("ModNetworking", "MailAdminSendPayload handler", "empty title");
                    return;
                }
                // 物品附件的 NBT 序列化需要 registryAccess，只能在服务端线程做
                List<MailAttachment> attachments = convertAttachments(payload.attachments(), server);
                List<TargetSpec> targets = payload.targets();
                String sender = player.getScoreboardName();
                String scopeSummary = MailManager.generateScopeSummary(targets);
                Long expireTime = MailManager.computeExpireTime(payload.expireOption());
                mailApi(player, "MailAdminSendPayload", () -> {
                    // 接收范围解析要查 LuckPerms，放在异步线程里做
                    Set<UUID> recipients = MailManager.resolveTargets(targets);
                    return MailApiClient.send(sender, payload.mailType(), targets, scopeSummary,
                            payload.title(), payload.body(), expireTime, attachments, recipients);
                }, result -> {
                    if (!result.success() || result.mail() == null) {
                        ServerPlayNetworking.send(player,
                                MailOpResultPayload.failure(null, mailApiFailure(result.message())));
                        return;
                    }
                    Mail mail = result.mail();
                    for (UUID recipient : result.recipients()) {
                        ServerPlayer online = server.getPlayerList().getPlayer(recipient);
                        if (online != null) {
                            ServerPlayNetworking.send(online,
                                    MailUpdatePayload.createUpdate(new MailRef(mail.getId()), mail));
                        }
                    }
                    MailManager.refreshUnreadFor(server, result.recipients());
                    ServerPlayNetworking.send(player, MailOpResultPayload.success(mail.getId(), "已发布"));
                    DebugLogger.SERVER.debug("ModNetworking", "Mail published: id={}, title={}, recipients={}", mail.getId(), mail.getTitle(), result.recipients().size());
                });
            });
            DebugLogger.SERVER.exiting("ModNetworking", "MailAdminSendPayload handler");
        });

        ServerPlayNetworking.registerGlobalReceiver(MailAdminEditPayload.ID, (payload, context) -> {
            DebugLogger.SERVER.entering("ModNetworking", "MailAdminEditPayload handler", "mailId=" + payload.mailId());
            var player = context.player();
            var server = player.level().getServer();
            if (server == null) return;
            server.execute(() -> {
                UUID mailId = payload.mailId();
                if (!MailPermissionHelper.hasMailPermission(player)) {
                    ServerPlayNetworking.send(player, MailOpResultPayload.failure(mailId, "没有权限"));
                    DebugLogger.SERVER.exiting("ModNetworking", "MailAdminEditPayload handler", "no permission");
                    return;
                }
                if (payload.cancel()) {
                    // 取消编辑：恢复 hidden=false，并把带各自状态的条目推回在线接收者
                    Set<UUID> onlineSnapshot = onlineUuids(server);
                    mailApi(player, "MailAdminEditPayload:cancel", () -> {
                        MailApiClient.HiddenResult hidden = MailApiClient.setHidden(mailId, false);
                        return new MailEditRestore(hidden, hidden.success()
                                ? MailApiClient.fetchRefs(mailId,
                                        intersectOnline(hidden.recipients(), onlineSnapshot))
                                : Map.of());
                    }, restore -> {
                        MailApiClient.HiddenResult hidden = restore.hidden();
                        if (!hidden.success()) {
                            ServerPlayNetworking.send(player,
                                    MailOpResultPayload.failure(mailId, mailApiFailure(hidden.message())));
                            return;
                        }
                        pushMailToOnline(server, hidden.mail(), restore.refs());
                        ServerPlayNetworking.send(player, MailOpResultPayload.success(mailId, "已取消编辑"));
                        DebugLogger.SERVER.debug("ModNetworking", "Mail edit cancelled: mailId={}", mailId);
                    });
                    return;
                }
                List<MailAttachment> attachments = convertAttachments(payload.attachments(), server);
                List<TargetSpec> targets = payload.targets();
                String sender = player.getScoreboardName();
                String scopeSummary = MailManager.generateScopeSummary(targets);
                Long expireTime = MailManager.computeExpireTime(payload.expireOption());
                Set<UUID> onlineSnapshot = onlineUuids(server);
                mailApi(player, "MailAdminEditPayload", () -> {
                    Set<UUID> recipients = MailManager.resolveTargets(targets);
                    // hidden=false：保存修改的同时结束编辑期间的隐藏
                    MailApiClient.EditResult edit = MailApiClient.edit(mailId, sender, payload.mailType(), targets,
                            scopeSummary, payload.title(), payload.body(), expireTime, attachments,
                            recipients, false);
                    return new MailEditOutcome(edit, edit.success()
                            ? MailApiClient.fetchRefs(mailId, intersectOnline(edit.recipients(), onlineSnapshot))
                            : Map.of());
                }, outcome -> {
                    MailApiClient.EditResult edit = outcome.edit();
                    if (!edit.success()) {
                        ServerPlayNetworking.send(player, MailOpResultPayload.failure(mailId,
                                edit.message().isBlank() ? "编辑失败，邮件可能已被撤回" : edit.message()));
                        DebugLogger.SERVER.exiting("ModNetworking", "MailAdminEditPayload handler", "edit rejected");
                        return;
                    }
                    ServerPlayNetworking.send(player, MailOpResultPayload.success(mailId, "已保存修改"));
                    pushMailToOnline(server, edit.mail(), outcome.refs());
                    // 接收范围收窄后已不再持有引用的玩家，通知其移除
                    for (UUID removed : edit.removed()) {
                        ServerPlayer online = server.getPlayerList().getPlayer(removed);
                        if (online != null) {
                            ServerPlayNetworking.send(online, MailUpdatePayload.createRemove(mailId));
                        }
                    }
                    List<UUID> affected = new ArrayList<>(edit.recipients());
                    affected.addAll(edit.removed());
                    MailManager.refreshUnreadFor(server, affected);
                    DebugLogger.SERVER.debug("ModNetworking", "Mail edited: mailId={}, recipients={}, removed={}", mailId, edit.recipients().size(), edit.removed().size());
                });
            });
            DebugLogger.SERVER.exiting("ModNetworking", "MailAdminEditPayload handler");
        });

        // 11. 请求已注册玩家名单（发布页「选取玩家」弹窗）
        ServerPlayNetworking.registerGlobalReceiver(MailPlayerListRequestPayload.ID, (payload, context) -> {
            DebugLogger.SERVER.entering("ModNetworking", "MailPlayerListRequestPayload handler");
            var player = context.player();
            var server = player.level().getServer();
            if (server == null) return;
            server.execute(() -> {
                if (!MailPermissionHelper.hasMailPermission(player)) {
                    ServerPlayNetworking.send(player, MailOpResultPayload.failure(null, "没有权限"));
                    DebugLogger.SERVER.exiting("ModNetworking", "MailPlayerListRequestPayload handler", "no permission");
                    return;
                }
                List<String> names = AccountDataStorage.getAll()
                        .values().stream()
                        .map(account -> account.username)
                        .filter(name -> name != null && !name.isBlank())
                        .distinct()
                        .sorted(String.CASE_INSENSITIVE_ORDER)
                        .toList();
                ServerPlayNetworking.send(player, new MailPlayerListPayload(names));
                DebugLogger.SERVER.debug("ModNetworking", "Sent registered player list to {}: {} entries", player.getScoreboardName(), names.size());
            });
            DebugLogger.SERVER.exiting("ModNetworking", "MailPlayerListRequestPayload handler");
        });

        DebugLogger.SERVER.exiting("ModNetworking", "initialize");
    }

    /** 编辑预填的两步结果：详情 + （必要时）隐藏操作。 */
    private record MailEditPrefill(MailApiClient.DetailResult detail, MailApiClient.HiddenResult hidden) {
    }

    /** 取消编辑的两步结果：恢复显示 + 各在线接收者的引用。 */
    private record MailEditRestore(MailApiClient.HiddenResult hidden, Map<UUID, MailRef> refs) {
    }

    /** 保存编辑的两步结果：编辑结果 + 编辑后各接收者的引用。 */
    private record MailEditOutcome(MailApiClient.EditResult edit, Map<UUID, MailRef> refs) {
    }

    /** 领取奖励的结果：成功时 detail 为 null，失败时用它把权威条目推回客户端。 */
    private record MailClaimOutcome(MailApiClient.ClaimResult claim, MailApiClient.DetailResult detail) {
    }

    /**
     * 异步执行一次邮件 Api 调用，并把结果交回服务端主线程处理。
     * <p>
     * 邮件数据在 Api 服务端，每个操作都要走 HTTP；同步等待会直接卡住 tick，
     * 所以统一「异步请求 + {@code server.execute} 回主线程」（与账户系统一致）。
     * 结果到达时玩家已下线则直接丢弃。
     * </p>
     *
     * @param player  发起操作的玩家
     * @param label   日志标签
     * @param call    在异步线程执行的 Api 调用
     * @param handler 在主线程执行的结果处理
     */
    private static <T> void mailApi(net.minecraft.server.level.ServerPlayer player, String label,
            java.util.function.Supplier<T> call, java.util.function.Consumer<T> handler) {
        mailApi(player, label, call, handler, true);
    }

    /**
     * 同上，但可指定玩家下线后是否仍然执行结果处理。
     *
     * @param skipWhenOffline true 时玩家下线即丢弃结果；领取奖励需要传 false 以便记录补发线索
     */
    private static <T> void mailApi(net.minecraft.server.level.ServerPlayer player, String label,
            java.util.function.Supplier<T> call, java.util.function.Consumer<T> handler, boolean skipWhenOffline) {
        var server = player.level().getServer();
        if (server == null) return;
        CompletableFuture.supplyAsync(call).whenComplete((result, error) -> server.execute(() -> {
            if (error != null) {
                DebugLogger.SERVER.exception("ModNetworking", label, error);
                if (!player.hasDisconnected()) {
                    ServerPlayNetworking.send(player, MailOpResultPayload.failure(null, "邮件服务请求失败"));
                }
                return;
            }
            if (result == null) {
                DebugLogger.SERVER.warn("ModNetworking", "{} 未取得 Api 结果", label);
                return;
            }
            if (skipWhenOffline && player.hasDisconnected()) {
                DebugLogger.SERVER.debug("ModNetworking", "{} 结果到达时玩家已下线，丢弃", label);
                return;
            }
            handler.accept(result);
        }));
    }

    /** 统一的 Api 失败提示文案。 */
    private static String mailApiFailure(String message) {
        return message == null || message.isBlank() ? "邮件服务不可用" : message;
    }

    /**
     * 在主线程快照当前在线玩家 UUID，供异步阶段收窄批量查询范围。
     * <p>玩家列表不是线程安全的，异步线程里不能直接遍历。</p>
     */
    private static Set<UUID> onlineUuids(net.minecraft.server.MinecraftServer server) {
        Set<UUID> uuids = new HashSet<>();
        for (ServerPlayer online : server.getPlayerList().getPlayers()) {
            uuids.add(online.getUUID());
        }
        return uuids;
    }

    /**
     * 取交集：群发邮件的接收者可能上千，而批量查询只需要覆盖当前在线的那部分。
     * <p>快照可能略微过期无妨——真正发包前还会再查一次玩家列表。</p>
     */
    private static List<UUID> intersectOnline(Collection<UUID> recipients, Set<UUID> online) {
        List<UUID> result = new ArrayList<>();
        for (UUID uuid : recipients) {
            if (online.contains(uuid)) {
                result.add(uuid);
            }
        }
        return result;
    }

    /**
     * 玩家侧状态变更（已读 / 星标 / 取消星标 / 删除）。
     * <p>客户端已做乐观更新，这里只需回推权威未读数；删除额外推一条移除。</p>
     */
    private static void mailStateAction(net.minecraft.server.level.ServerPlayer player, UUID mailId,
            String action, boolean removeFromClient) {
        UUID uuid = player.getUUID();
        mailApi(player, "MailActionPayload:" + action, () -> MailApiClient.action(uuid, mailId, action), result -> {
            if (!result.success()) {
                DebugLogger.SERVER.warn("ModNetworking", "邮件操作 {} 失败: mailId={}, {}", action, mailId, result.message());
                return;
            }
            if (removeFromClient) {
                ServerPlayNetworking.send(player, MailUpdatePayload.createRemove(mailId));
            }
            // 任何操作都可能改变未读数，统一回推权威值（修复红点不消失 / 空信箱仍显示数量）
            MailManager.sendUnread(player, result.unread());
            DebugLogger.SERVER.debug("ModNetworking", "Mail action {} processed for {}", action, player.getScoreboardName());
        });
    }

    /**
     * 领取奖励。
     * <p>
     * Api 先原子写入 claimed 并返回附件，再由 {@link MailManager#applyAttachments}
     * 在主线程实际发放：宁可在极端情况下丢一次奖励，也不能让同一封邮件被领两次。
     * 因此玩家恰好在这一次 HTTP 往返期间下线时，必须留下可补发的日志。
     * </p>
     */
    private static void mailClaim(net.minecraft.server.level.ServerPlayer player, UUID mailId) {
        UUID uuid = player.getUUID();
        mailApi(player, "MailActionPayload:CLAIM", () -> {
            MailApiClient.ClaimResult claim = MailApiClient.claim(uuid, mailId);
            // 失败时顺手取回权威条目，用来撤销客户端的乐观更新
            return claim.success()
                    ? new MailClaimOutcome(claim, null)
                    : new MailClaimOutcome(claim, MailApiClient.fetchDetail(mailId, uuid));
        }, outcome -> {
            MailApiClient.ClaimResult claim = outcome.claim();
            if (!claim.success()) {
                if (player.hasDisconnected()) return;
                ServerPlayNetworking.send(player, MailOpResultPayload.failure(mailId,
                        claim.message().isBlank() ? "领取失败" : claim.message()));
                MailApiClient.DetailResult detail = outcome.detail();
                if (detail != null && detail.success() && detail.mail() != null) {
                    MailRef ref = detail.ref() != null ? detail.ref() : new MailRef(mailId);
                    ServerPlayNetworking.send(player, MailUpdatePayload.createUpdate(ref, detail.mail()));
                }
                return;
            }
            if (player.hasDisconnected()) {
                MOD_LOG.warn(
                        "玩家 {} 在领取邮件 {} 期间下线：Api 已记为已领取但奖励未发放，需要管理员补发",
                        player.getScoreboardName(), mailId);
                return;
            }
            // Api 已记账，这里在主线程实际发放
            MailManager.applyAttachments(player, claim.mail());
            MailRef ref = claim.ref() != null ? claim.ref() : new MailRef(mailId, true, false, true);
            ServerPlayNetworking.send(player, MailUpdatePayload.createUpdate(ref, claim.mail()));
            ServerPlayNetworking.send(player, MailOpResultPayload.success(mailId, "已领取奖励"));
            MailManager.sendUnread(player, claim.unread());
        }, false);
    }

    private static LevelChunk editableChunk(ServerPlayer player, BlockPos pos) {
        if (player.hasDisconnected() || !player.isAlive() || !player.mayBuild()
                || AuthPlayerHelper.shouldBlockActions(player)
                || !(player.distanceToSqr(Vec3.atCenterOf(pos)) <= 64.0)
                || !player.level().isInWorldBounds(pos)) {
            return null;
        }
        return LoadedChunks.get(player.level(), pos);
    }

    /** 以当前连接的玩家身份读写个人设置，返回持久化后的状态。 */
    private static void handlePlayerSettings(ServerPlayer player, PlayerSettingsRequestPayload request) {
        if (player.hasDisconnected() || AuthPlayerHelper.shouldBlockActions(player)
                || !ServerPlayNetworking.canSend(player, PlayerSettingsStatePayload.ID)) {
            return;
        }

        UUID playerId = player.getUUID();
        if (request.option() == PlayerSettingsRequestPayload.Option.DOUBLE_DOORS
                && DoubleDoorsState.isEnabled(playerId) != request.enabled()) {
            DoubleDoorsState.setEnabled(playerId, request.enabled());
        } else if (request.option() == PlayerSettingsRequestPayload.Option.DAMAGE_NUMBERS
                && LuckPermsHelper.checkPermission(player.createCommandSourceStack(),
                        LuckPermsHelper.PERMISSION_DAMAGE_NUMBERS, Commands.LEVEL_ALL)
                && FunctionToggleManager.isEnabled(playerId, FunctionToggleManager.KEY_DAMAGE_NUMBERS)
                        != request.enabled()) {
            FunctionToggleManager.setEnabled(playerId, FunctionToggleManager.KEY_DAMAGE_NUMBERS, request.enabled());
        }

        ServerPlayNetworking.send(player, new PlayerSettingsStatePayload(request.requestId(),
                DoubleDoorsState.isEnabled(playerId),
                FunctionToggleManager.isEnabled(playerId, FunctionToggleManager.KEY_DAMAGE_NUMBERS)));
    }

    /** 把一封邮件按各接收者自己的引用状态推给在线玩家。 */
    private static void pushMailToOnline(net.minecraft.server.MinecraftServer server, Mail mail,
            Map<UUID, MailRef> refs) {
        if (mail == null) return;
        for (Map.Entry<UUID, MailRef> entry : refs.entrySet()) {
            ServerPlayer online = server.getPlayerList().getPlayer(entry.getKey());
            if (online != null) {
                ServerPlayNetworking.send(online, MailUpdatePayload.createUpdate(entry.getValue(), mail));
            }
        }
    }

    /** 安全解析账户 UUID；账户缺失或格式非法时返回 null。 */
    private static UUID accountUuid(top.csituka.youzaiworldcore.account.data.PlayerAccount account) {
        if (account == null || account.uuid == null || account.uuid.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(account.uuid);
        } catch (IllegalArgumentException ignored) {
            DebugLogger.SERVER.warn("ModNetworking", "账户 UUID 格式无效：{}", account.username);
            return null;
        }
    }

    /**
     * 将网络传输的 AttachmentData（含 ItemStack）转换为存储用的 MailAttachment（NBT 字符串）。
     * <p>需要 {@code registryAccess()}，必须在服务端线程调用。</p>
     */
    private static List<MailAttachment> convertAttachments(
            List<AttachmentData> dataList, net.minecraft.server.MinecraftServer server) {
        if (dataList == null) return List.of();
        var lookup = server.registryAccess();
        return dataList.stream().map(ad -> {
            String itemNbt = null;
            if (ad.itemStack() != null && !ad.itemStack().isEmpty()) {
                try {
                    net.minecraft.nbt.CompoundTag tag = (net.minecraft.nbt.CompoundTag)
                            net.minecraft.world.item.ItemStack.CODEC.encodeStart(
                                    lookup.createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE),
                                    ad.itemStack()).getOrThrow();
                    itemNbt = tag.toString();
                } catch (Exception e) {
                    DebugLogger.SERVER.error("ModNetworking", "序列化物品附件失败: {}", e.getMessage());
                }
            }
            return new MailAttachment(ad.type(), ad.data(), ad.amount(), itemNbt,
                    itemNbt == null ? 0 : top.csituka.youzaiworldcore.util.ItemStackNbtUpgrader.currentDataVersion());
        }).collect(java.util.stream.Collectors.toList());
    }
}
