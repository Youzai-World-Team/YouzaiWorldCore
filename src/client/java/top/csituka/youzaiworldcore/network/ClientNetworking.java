package top.csituka.youzaiworldcore.network;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import top.csituka.youzaiworldcore.client.realm.CloudGateWindows;
import top.csituka.youzaiworldcore.client.screen.LoginScreen;
import top.csituka.youzaiworldcore.client.screen.AccountManagementScreen;
import top.csituka.youzaiworldcore.account.util.AuthPlayerHelper;
import top.csituka.youzaiworldcore.client.screen.MenuScreen;
import top.csituka.youzaiworldcore.client.screen.PermissionEditorScreen;
import top.csituka.youzaiworldcore.client.screen.PasswordResetScreen;
import top.csituka.youzaiworldcore.client.screen.RegisterScreen;
import top.csituka.youzaiworldcore.client.screen.RegistrationEmailScreen;
import top.csituka.youzaiworldcore.client.screen.block.LargeSignEditScreen;
import top.csituka.youzaiworldcore.client.screen.block.TeleportAnchorNameScreen;
import top.csituka.youzaiworldcore.client.screen.block.TeleportAnchorScreen;
import top.csituka.youzaiworldcore.client.screen.block.WirelessRedstoneChannelScreen;
import top.csituka.youzaiworldcore.client.screen.element.AboutMeMenuElements;
import top.csituka.youzaiworldcore.client.screen.element.MainMenuElements;
import top.csituka.youzaiworldcore.client.screen.element.MenuElementGroup;
import top.csituka.youzaiworldcore.client.screen.element.SettingsMenuElements;
import top.csituka.youzaiworldcore.client.screen.element.SwitchWorldMenuElements;
import top.csituka.youzaiworldcore.client.FunctionToggleClientState;
import top.csituka.youzaiworldcore.client.InPlaceRespawnClientState;
import top.csituka.youzaiworldcore.client.cosmetic.CosmeticClientManager;
import top.csituka.youzaiworldcore.client.hud.AdventureLevelHudRenderer;
import top.csituka.youzaiworldcore.client.render.DamageNumberRenderer;
import top.csituka.youzaiworldcore.client.skill.ClientAttributeData;
import top.csituka.youzaiworldcore.mana.ManaManager;
import top.csituka.youzaiworldcore.client.screen.MailNavigationRequests;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.util.Map;
import java.util.HashMap;

@SuppressWarnings("null")
public class ClientNetworking {

    private static final Map<String, MenuElementGroup> MENU_MAP = new HashMap<>();

    static {
        MENU_MAP.put("main", new MainMenuElements());
        MENU_MAP.put("switch_world", new SwitchWorldMenuElements());
        MENU_MAP.put("settings", new SettingsMenuElements());
        MENU_MAP.put("about_me", new AboutMeMenuElements());
    }

    public static void initialize() {
        ClientPlayNetworking.registerGlobalReceiver(CloudGatePackets.View.ID, (payload, context) ->
                context.client().execute(() -> CloudGateWindows.receive(payload)));
        ClientPlayNetworking.registerGlobalReceiver(CloudGatePackets.Column.ID, (payload, context) ->
                context.client().execute(() -> CloudGateWindows.receive(payload)));
        ClientPlayNetworking.registerGlobalReceiver(ChatPrivacyPayload.ID, (payload, context) -> {
            var connection = context.player().connection;
            context.client().execute(() -> top.csituka.youzaiworldcore.client.chat.ChatPrivacyClient.receive(context.client(), connection, payload));
        });
        ClientPlayNetworking.registerGlobalReceiver(DimensionsPayload.ID, (payload, context) ->
                context.client().execute(() -> top.csituka.youzaiworldcore.client.dimension.DimensionNames.receive(context.client(), payload)));
        ClientPlayNetworking.registerGlobalReceiver(GuideBookPackets.Snapshot.ID, (payload, context) ->
                context.client().execute(() -> top.csituka.youzaiworldcore.client.guidebook.GuideBookClient.receive(payload)));
        DebugLogger.CLIENT.entering("ClientNetworking", "initialize");
        ClientPlayNetworking.registerGlobalReceiver(top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.Reply.ID, (payload, context) ->
                context.client().execute(() -> top.csituka.youzaiworldcore.client.netmusic.NetMusicClient.receiveMenu(context.client(), payload)));
        ClientPlayNetworking.registerGlobalReceiver(top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets.PlayerPickerReply.ID,
                (payload, context) -> context.client().execute(() ->
                        top.csituka.youzaiworldcore.client.netmusic.NetMusicClient.receivePlayerPicker(context.client(), payload)));
        ClientPlayNetworking.registerGlobalReceiver(top.csituka.youzaiworldcore.netmusic.NetMusicPackets.State.ID, (payload, context) ->
                context.client().execute(() -> top.csituka.youzaiworldcore.client.netmusic.NetMusicClient.receive(context.client(), payload)));
        ClientPlayNetworking.registerGlobalReceiver(top.csituka.youzaiworldcore.netmusic.NetMusicPackets.Invite.ID, (payload, context) ->
                context.client().execute(() -> top.csituka.youzaiworldcore.client.netmusic.NetMusicClient.receiveInvite(context.client(), payload)));
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(
                client -> MailNavigationRequests.tick());
        net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents.DISCONNECT.register(
                (handler, client) -> {
                    MailNavigationRequests.clear();
                    top.csituka.youzaiworldcore.client.dimension.DimensionNames.clear();
                    top.csituka.youzaiworldcore.client.tpa.TpaToast.clear();
                });
        ClientPlayNetworking.registerGlobalReceiver(WorldPoolMenuStatePayload.ID, (payload, context) ->
                context.client().execute(() -> {
                    if (context.client().gui.screen() instanceof MenuScreen menu) menu.applyWorldPoolState(payload);
                }));
        ClientPlayNetworking.registerGlobalReceiver(AdminMenuStatePayload.ID, (payload, context) ->
                context.client().execute(() -> {
                    if (context.client().gui.screen() instanceof MenuScreen menu) menu.applyAdminMenuState(payload);
                }));
        ClientPlayNetworking.registerGlobalReceiver(PermissionEditorStatePayload.ID, (payload, context) ->
                context.client().execute(() -> {
                    if (context.client().gui.screen() instanceof PermissionEditorScreen screen) screen.applyState(payload);
                }));
        ClientPlayNetworking.registerGlobalReceiver(AdminEventStatePayload.ID, (payload, context) ->
                context.client().execute(() -> {
                    if (context.client().gui.screen() instanceof MenuScreen menu) menu.applyAdminEventState(payload);
                }));
        ClientPlayNetworking.registerGlobalReceiver(WorldPoolTeleportResultPayload.ID, (payload, context) ->
                context.client().execute(() -> {
                    if (context.client().gui.screen() instanceof MenuScreen menu) menu.applyWorldPoolResult(payload);
                }));
        ClientPlayNetworking.registerGlobalReceiver(PlayerSettingsStatePayload.ID, (payload, context) ->
                context.client().execute(() -> {
                    if (context.client().gui.screen() instanceof MenuScreen menu)
                        menu.applyPlayerSettings(payload);
                }));
        ClientPlayNetworking.registerGlobalReceiver(MapSessionPayload.ID, (payload, context) ->
                top.csituka.youzaiworldcore.client.map.MapClient.receive(context.client(), () -> top.csituka.youzaiworldcore.client.map.MapClient.session(payload)));
        ClientPlayNetworking.registerGlobalReceiver(MapTilePayload.ID, (payload, context) ->
                top.csituka.youzaiworldcore.client.map.MapClient.receive(context.client(), () -> top.csituka.youzaiworldcore.client.map.MapClient.tile(payload)));
        ClientPlayNetworking.registerGlobalReceiver(MapWaypointsPayload.ID, (payload, context) ->
                top.csituka.youzaiworldcore.client.map.MapClient.receive(context.client(), () -> top.csituka.youzaiworldcore.client.map.MapClient.waypoints(payload)));
        ClientPlayNetworking.registerGlobalReceiver(MapMobSnapshotPayload.ID, (payload, context) ->
                top.csituka.youzaiworldcore.client.map.MapClient.receive(context.client(), () -> top.csituka.youzaiworldcore.client.map.MapMobRadar.receive(payload)));
        ClientPlayNetworking.registerGlobalReceiver(MapSocialPayload.ID, (payload, context) ->
                context.client().execute(() -> top.csituka.youzaiworldcore.client.map.MapClient.receiveSocial(payload)));
        ClientPlayNetworking.registerGlobalReceiver(MapLivePayload.ID, (payload, context) ->
                top.csituka.youzaiworldcore.client.map.MapClient.receive(context.client(), () -> top.csituka.youzaiworldcore.client.map.MapClient.live(payload)));
        ClientPlayNetworking.registerGlobalReceiver(MapActionResultPayload.ID, (payload, context) ->
                top.csituka.youzaiworldcore.client.map.MapClient.receive(context.client(), () -> top.csituka.youzaiworldcore.client.map.MapClient.actionResult(payload)));
        DebugLogger.CLIENT.debug("ClientNetworking", "已注册地图会话、地形、路径点、雷达及操作确认接收器");

        ClientPlayNetworking.registerGlobalReceiver(CosmeticReadyPayload.ID, (payload, context) ->
                context.client().execute(() -> CosmeticClientManager.onReady(payload)));
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: CosmeticReadyPayload");

        ClientPlayNetworking.registerGlobalReceiver(MojangAuthChallengePayload.ID, (payload, context) ->
                context.client().execute(() -> CosmeticClientManager.onMojangAuthChallenge(payload)));
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: MojangAuthChallengePayload");

        ClientPlayNetworking.registerGlobalReceiver(CosmeticUploadResultPayload.ID, (payload, context) ->
                context.client().execute(() -> CosmeticClientManager.onUploadResult(payload)));
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: CosmeticUploadResultPayload");

        ClientPlayNetworking.registerGlobalReceiver(CosmeticInfoPayload.ID, (payload, context) ->
                context.client().execute(() -> CosmeticClientManager.onInfo(payload)));
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: CosmeticInfoPayload");

        ClientPlayNetworking.registerGlobalReceiver(CosmeticDataPayload.ID, (payload, context) ->
                context.client().execute(() -> CosmeticClientManager.onData(payload)));
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: CosmeticDataPayload");

        ClientPlayNetworking.registerGlobalReceiver(MojangSkinPayload.ID, (payload, context) ->
                context.client().execute(() -> CosmeticClientManager.onMojangSkin(payload)));
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: MojangSkinPayload");

        ClientPlayNetworking.registerGlobalReceiver(TitleStatePayload.ID, (payload, context) ->
                context.client().execute(() ->
                        top.csituka.youzaiworldcore.client.title.TitleClientState.apply(payload)));
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: TitleStatePayload");

        ClientPlayNetworking.registerGlobalReceiver(AfkStatePayload.ID, (payload, context) ->
                context.client().execute(() ->
                        top.csituka.youzaiworldcore.client.afk.AfkClientState.apply(payload)));
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: AfkStatePayload");

        ClientPlayNetworking.registerGlobalReceiver(TpaRequestPayload.ID, (payload, context) ->
                context.client().execute(() -> top.csituka.youzaiworldcore.client.tpa.TpaToast
                        .show(payload.requesterName())));
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: TpaRequestPayload");

        ClientPlayNetworking.registerGlobalReceiver(InPlaceRespawnInfoPayload.ID, (payload, context) ->
                context.client().execute(() -> InPlaceRespawnClientState.updateInfo(
                        payload.enabled(), payload.requiredLevel())));
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: InPlaceRespawnInfoPayload");

        ClientPlayNetworking.registerGlobalReceiver(InPlaceRespawnResultPayload.ID, (payload, context) ->
                context.client().execute(() -> {
                    if (payload.approved()) {
                        if (context.client().player != null && !context.client().player.isAlive()) {
                            context.client().player.respawn();
                        }
                        return;
                    }
                    InPlaceRespawnClientState.applyRejection(
                            payload.reason(), payload.requiredLevel(), payload.currentLevel());
                }));
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: InPlaceRespawnResultPayload");

        ClientPlayNetworking.registerGlobalReceiver(OpenMenuPayload.ID, (payload, context) -> {
            DebugLogger.CLIENT.entering("ClientNetworking", "OpenMenuPayload handler");
            Minecraft client = context.client();
            client.execute(() -> {
                // 服务端远程打开菜单不代表玩家产生输入，实际操作由输入追踪器记录。
                MenuElementGroup element = MENU_MAP.get(payload.menuName());
                boolean hasElement = element != null;
                DebugLogger.CLIENT.branch("ClientNetworking", "MENU_MAP contains menuName", hasElement, "menuName=" + payload.menuName());
                if (hasElement) {
                    client.setScreenAndShow(new MenuScreen(element));
                }
            });
            DebugLogger.CLIENT.exiting("ClientNetworking", "OpenMenuPayload handler");
        });
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: OpenMenuPayload");

        ClientPlayNetworking.registerGlobalReceiver(OpenAuthScreenPayload.ID, (payload, context) -> {
            DebugLogger.CLIENT.entering("ClientNetworking", "OpenAuthScreenPayload handler");
            Minecraft client = context.client();
            client.execute(() -> {
                // 只有目标界面已经打开时才跳过；登出或管理员重置密码时，必须允许登录界面替换旧的注册界面。
                Screen currentScreen = client.gui.screen();
                boolean isRegisterScreen = currentScreen instanceof RegisterScreen;
                boolean isLoginScreen = currentScreen instanceof LoginScreen;
                boolean isPasswordResetScreen = currentScreen instanceof PasswordResetScreen;
                DebugLogger.CLIENT.branch("ClientNetworking", "currentScreen instanceof RegisterScreen", isRegisterScreen);
                DebugLogger.CLIENT.branch("ClientNetworking", "currentScreen instanceof LoginScreen", isLoginScreen);
                String type = payload.screenType();
                String username = payload.username();
                if (client.hasSingleplayerServer()
                        && top.csituka.youzaiworldcore.client.config.ClientExternalSettings.isDevModeEnabled()
                        && AuthPlayerHelper.isDeveloperPlayerName(username)) {
                    DebugLogger.CLIENT.debug("ClientNetworking", "开发者单人测试玩家 {} 忽略账户认证界面请求", username);
                    return;
                }
                boolean isRegister = "register".equals(type);
                DebugLogger.CLIENT.branch("ClientNetworking", "screenType == register", isRegister);
                boolean isLogin = "login".equals(type);
                boolean targetScreenAlreadyOpen = (isRegister && isRegisterScreen)
                        || (isLogin && (isLoginScreen || isPasswordResetScreen));
                DebugLogger.CLIENT.branch("ClientNetworking", "target auth screen already open", targetScreenAlreadyOpen);
                if (targetScreenAlreadyOpen) {
                    DebugLogger.CLIENT.exiting("ClientNetworking", "OpenAuthScreenPayload handler (skipped, target screen already open)");
                    return;
                }
                if (isRegister) {
                    client.setScreenAndShow(new RegisterScreen(username));
                } else if (isLogin) {
                    client.setScreenAndShow(new LoginScreen(username));
                }
            });
            DebugLogger.CLIENT.exiting("ClientNetworking", "OpenAuthScreenPayload handler");
        });
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: OpenAuthScreenPayload");

        ClientPlayNetworking.registerGlobalReceiver(RegistrationEmailStatePayload.ID, (payload, context) -> {
            DebugLogger.CLIENT.entering("ClientNetworking", "RegistrationEmailStatePayload handler");
            Minecraft client = context.client();
            client.execute(() -> {
                Screen currentScreen = client.gui.screen();
                if (currentScreen instanceof RegistrationEmailScreen emailScreen
                        && emailScreen.matchesSession(payload.sessionId())) {
                    emailScreen.applyState(payload);
                    return;
                }
                if (payload.state() == RegistrationEmailStatePayload.State.REQUIRED) {
                    String username = client.player == null ? "" : client.player.getScoreboardName();
                    client.setScreenAndShow(new RegistrationEmailScreen(
                            username, payload.sessionId(), payload.expiresInSeconds()));
                } else if (payload.state() == RegistrationEmailStatePayload.State.EXPIRED
                        && currentScreen instanceof RegisterScreen) {
                    String username = client.player == null ? "" : client.player.getScoreboardName();
                    client.setScreenAndShow(new RegisterScreen(username));
                }
            });
            DebugLogger.CLIENT.exiting("ClientNetworking", "RegistrationEmailStatePayload handler");
        });
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: RegistrationEmailStatePayload");

        ClientPlayNetworking.registerGlobalReceiver(PasswordResetStatePayload.ID, (payload, context) -> {
            DebugLogger.CLIENT.entering("ClientNetworking", "PasswordResetStatePayload handler");
            Minecraft client = context.client();
            client.execute(() -> {
                Screen currentScreen = client.gui.screen();
                if (currentScreen instanceof PasswordResetScreen resetScreen) {
                    resetScreen.applyState(payload);
                }
            });
            DebugLogger.CLIENT.exiting("ClientNetworking", "PasswordResetStatePayload handler");
        });
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: PasswordResetStatePayload");

        ClientPlayNetworking.registerGlobalReceiver(AccountManagementStatePayload.ID, (payload, context) -> {
            DebugLogger.CLIENT.entering("ClientNetworking", "AccountManagementStatePayload handler");
            Minecraft client = context.client();
            client.execute(() -> {
                Screen currentScreen = client.gui.screen();
                if (currentScreen instanceof AccountManagementScreen accountScreen) {
                    accountScreen.applyState(payload);
                }
            });
            DebugLogger.CLIENT.exiting("ClientNetworking", "AccountManagementStatePayload handler");
        });
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: AccountManagementStatePayload");

        ClientPlayNetworking.registerGlobalReceiver(TeleportAnchorListPayload.TYPE, (payload, context) -> {
            DebugLogger.CLIENT.entering("ClientNetworking", "TeleportAnchorListPayload handler");
            context.client().execute(() -> {
                context.client().setScreenAndShow(new TeleportAnchorScreen(
                        payload.points(), payload.currentPos(), payload.currentDim(),
                        payload.entryType(), payload.entryHand()));
            });
            DebugLogger.CLIENT.exiting("ClientNetworking", "TeleportAnchorListPayload handler");
        });
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: TeleportAnchorListPayload");

        ClientPlayNetworking.registerGlobalReceiver(TeleportAnchorOpenNamePayload.TYPE, (payload, context) -> {
            DebugLogger.CLIENT.entering("ClientNetworking", "TeleportAnchorOpenNamePayload handler");
            context.client().execute(() -> {
                context.client().setScreenAndShow(
                        new TeleportAnchorNameScreen(payload.pos(), payload.dimension()));
            });
            DebugLogger.CLIENT.exiting("ClientNetworking", "TeleportAnchorOpenNamePayload handler");
        });
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: TeleportAnchorOpenNamePayload");

        // 注册大字牌编辑界面处理器（服务端已校验未涂蜡且玩家有建造权限）
        ClientPlayNetworking.registerGlobalReceiver(LargeSignOpenEditPayload.TYPE, (payload, context) -> {
            DebugLogger.CLIENT.entering("ClientNetworking", "LargeSignOpenEditPayload handler");
            context.client().execute(() -> {
                context.client().setScreenAndShow(
                        new LargeSignEditScreen(payload.pos(), payload.currentText()));
            });
            DebugLogger.CLIENT.exiting("ClientNetworking", "LargeSignOpenEditPayload handler");
        });
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: LargeSignOpenEditPayload");

        // 注册无线红石频道设置界面处理器（服务端已校验方块实体存在且玩家有建造权限）
        ClientPlayNetworking.registerGlobalReceiver(WirelessRedstoneOpenChannelPayload.TYPE, (payload, context) -> {
            DebugLogger.CLIENT.entering("ClientNetworking", "WirelessRedstoneOpenChannelPayload handler");
            context.client().execute(() -> {
                context.client().setScreenAndShow(new WirelessRedstoneChannelScreen(
                        payload.pos(), payload.currentChannel(), payload.transmitter()));
            });
            DebugLogger.CLIENT.exiting("ClientNetworking", "WirelessRedstoneOpenChannelPayload handler");
        });
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: WirelessRedstoneOpenChannelPayload");

        // 注册传送石蓄力打断处理器：服务端已停止使用物品，客户端同步停手，避免一直保持蓄力动作
        ClientPlayNetworking.registerGlobalReceiver(TeleportStoneInterruptPayload.TYPE, (payload, context) -> {
            DebugLogger.CLIENT.entering("ClientNetworking", "TeleportStoneInterruptPayload handler");
            Minecraft client = context.client();
            client.execute(() -> {
                if (client.player != null && client.player.isUsingItem() && client.gameMode != null) {
                    client.gameMode.releaseUsingItem(client.player);
                }
            });
            DebugLogger.CLIENT.exiting("ClientNetworking", "TeleportStoneInterruptPayload handler");
        });
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: TeleportStoneInterruptPayload");

        ClientPlayNetworking.registerGlobalReceiver(ManaSyncPayload.ID, (payload, context) -> {
            context.client().execute(() -> {
                ManaManager.setClientMana(payload.mana());
            });
        });
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: ManaSyncPayload");

        ClientPlayNetworking.registerGlobalReceiver(LevelExpSyncPayload.ID, (payload, context) -> {
            context.client().execute(() -> {
                AdventureLevelHudRenderer.onExpGained(
                        payload.level(),
                        payload.currentExp(),
                        payload.neededExp(),
                        payload.gainedExp(),
                        payload.leveledUp()
                );
            });
        });
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: LevelExpSyncPayload");

        ClientPlayNetworking.registerGlobalReceiver(DamageNumberPayload.ID, (payload, context) ->
                context.client().execute(() -> DamageNumberRenderer.add(
                        payload.x(), payload.y(), payload.z(), payload.entityHeight(), payload.damage())));
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: DamageNumberPayload");

        ClientPlayNetworking.registerGlobalReceiver(AttributeSyncPayload.TYPE, (payload, context) -> {
            context.client().execute(() -> {
                ClientAttributeData.update(payload);
            });
        });
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: AttributeSyncPayload");
        ClientPlayNetworking.registerGlobalReceiver(AttributeUpgradeResultPayload.ID, (payload, context) -> {
            var connection = context.client().getConnection();
            context.client().execute(() -> top.csituka.youzaiworldcore.client.skill.AttributeUpgradeRequests.receive(payload, connection));
        });

        ClientPlayNetworking.registerGlobalReceiver(PetMenuStatePayload.ID, (payload, context) -> {
            var connection = context.client().getConnection();
            context.client().execute(() -> {
                if (context.client().gui.screen() instanceof MenuScreen menu)
                    menu.applyPetMenuState(payload, connection);
            });
        });

        // 邮件系统（Mail）—— 客户端 S2C 接收器

        ClientPlayNetworking.registerGlobalReceiver(OpenMailComposePayload.ID, (payload, context) -> {
            DebugLogger.CLIENT.entering("ClientNetworking", "OpenMailComposePayload handler");
            context.client().execute(() -> {
                var request = MailNavigationRequests.take(
                        MailNavigationRequests.Kind.COMPOSE, null);
                if (request != null) {
                    context.client().setScreenAndShow(new top.csituka.youzaiworldcore.client.screen.MailComposeScreen(
                            false, null, request.origin()));
                }
            });
            DebugLogger.CLIENT.exiting("ClientNetworking", "OpenMailComposePayload handler");
        });
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: OpenMailComposePayload");

        ClientPlayNetworking.registerGlobalReceiver(MailListPayload.ID, (payload, context) -> {
            DebugLogger.CLIENT.entering("ClientNetworking", "MailListPayload handler", "entries=" + payload.entries().size());
            context.client().execute(() -> {
                top.csituka.youzaiworldcore.client.MailClientState.currentInbox = new java.util.ArrayList<>(payload.entries());
                // 列表是权威快照，按它重算未读数，避免徽标与列表对不上
                top.csituka.youzaiworldcore.client.MailClientState.recalculateUnreadCount();
                // 菜单与独立信箱由 MailInbox 直接读取快照，收包不主动切页。
            });
            DebugLogger.CLIENT.exiting("ClientNetworking", "MailListPayload handler");
        });
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: MailListPayload");

        ClientPlayNetworking.registerGlobalReceiver(MailSentListPayload.ID, (payload, context) -> {
            DebugLogger.CLIENT.entering("ClientNetworking", "MailSentListPayload handler", "summaries=" + payload.summaries().size());
            context.client().execute(() -> {
                top.csituka.youzaiworldcore.client.MailClientState.currentSentList = new java.util.ArrayList<>(payload.summaries());
                var request = MailNavigationRequests.take(
                        MailNavigationRequests.Kind.SENT, null);
                if (request != null) {
                    context.client().setScreenAndShow(new top.csituka.youzaiworldcore.client.screen.MailSentScreen(
                            request.origin()));
                }
            });
            DebugLogger.CLIENT.exiting("ClientNetworking", "MailSentListPayload handler");
        });
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: MailSentListPayload");

        // 邮件更新（新增/移除/编辑预填）
        ClientPlayNetworking.registerGlobalReceiver(MailUpdatePayload.ID, (payload, context) -> {
            DebugLogger.CLIENT.entering("ClientNetworking", "MailUpdatePayload handler", "mode=" + payload.mode());
            context.client().execute(() -> {
                switch (payload.mode()) {
                    case MailUpdatePayload.MODE_UPDATE -> {
                        var inbox = top.csituka.youzaiworldcore.client.MailClientState.currentInbox;
                        boolean found = false;
                        for (int i = 0; i < inbox.size(); i++) {
                            if (inbox.get(i).mail().getId().equals(payload.mail().getId())) {
                                inbox.set(i, new MailStreamCodecs.MailRefAndMail(payload.ref(), payload.mail()));
                                found = true;
                                break;
                            }
                        }
                        if (!found) {
                            inbox.add(new MailStreamCodecs.MailRefAndMail(payload.ref(), payload.mail()));
                        }
                    }
                    case MailUpdatePayload.MODE_REMOVE -> {
                        top.csituka.youzaiworldcore.client.MailClientState.currentInbox
                                .removeIf(pair -> pair.mail().getId().equals(payload.removedMailId()));
                    }
                    case MailUpdatePayload.MODE_EDIT_PREFILL -> {
                        // 编辑预填：存储数据后打开 MailComposeScreen 编辑模式
                        DebugLogger.CLIENT.debug("ClientNetworking", "Edit prefill received: mailId={}, canEdit={}", payload.mail().getId(), payload.canEdit());
                        var request = MailNavigationRequests.take(
                                MailNavigationRequests.Kind.EDIT, payload.mail().getId());
                        if (request == null) {
                            if (payload.canEdit()) {
                                MailNavigationRequests.cancelAbandonedEdit(payload.mail().getId());
                            }
                        } else if (payload.canEdit()) {
                            top.csituka.youzaiworldcore.client.MailClientState.pendingEditData =
                                    new MailStreamCodecs.MailRefAndMail(payload.ref(), payload.mail());
                            context.client().setScreenAndShow(
                                    new top.csituka.youzaiworldcore.client.screen.MailComposeScreen(true, payload.mail().getId(),
                                            request.origin()));
                        } else {
                            notifyMailResult(context.client(), "已有玩家领取过附件，不可编辑，仅可撤回", false);
                        }
                    }
                }
                // 单条更新同样会改变未读数（如领取即已读），同步重算徽标
                top.csituka.youzaiworldcore.client.MailClientState.recalculateUnreadCount();
            });
            DebugLogger.CLIENT.exiting("ClientNetworking", "MailUpdatePayload handler");
        });
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: MailUpdatePayload");

        // 操作结果反馈：邮件界面打开时走顶部提示条，否则回落到聊天栏
        ClientPlayNetworking.registerGlobalReceiver(MailOpResultPayload.ID, (payload, context) -> {
            DebugLogger.CLIENT.entering("ClientNetworking", "MailOpResultPayload handler", "success=" + payload.success());
            context.client().execute(() -> {
                if (!payload.success()) MailNavigationRequests.failed(payload.mailId());
                notifyMailResult(context.client(),
                        payload.reason() != null ? payload.reason() : "", payload.success());
            });
            DebugLogger.CLIENT.exiting("ClientNetworking", "MailOpResultPayload handler");
        });
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: MailOpResultPayload");

        ClientPlayNetworking.registerGlobalReceiver(MailPlayerListPayload.ID, (payload, context) -> {
            DebugLogger.CLIENT.entering("ClientNetworking", "MailPlayerListPayload handler",
                    "players=" + payload.playerNames().size());
            context.client().execute(() ->
                    top.csituka.youzaiworldcore.client.MailClientState.registeredPlayers =
                            new java.util.ArrayList<>(payload.playerNames()));
            DebugLogger.CLIENT.exiting("ClientNetworking", "MailPlayerListPayload handler");
        });
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: MailPlayerListPayload");

        ClientPlayNetworking.registerGlobalReceiver(MailUnreadCountPayload.ID, (payload, context) -> {
            DebugLogger.CLIENT.entering("ClientNetworking", "MailUnreadCountPayload handler", "unread=" + payload.unreadCount());
            context.client().execute(() -> {
                top.csituka.youzaiworldcore.client.MailClientState.unreadCount = payload.unreadCount();
                top.csituka.youzaiworldcore.client.MailClientState.canSend = payload.canSend();
                // 菜单首页与收件箱子页在下一帧读取最新的未读数与发布权限。
            });
            DebugLogger.CLIENT.exiting("ClientNetworking", "MailUnreadCountPayload handler");
        });
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: MailUnreadCountPayload");

        // 老吴贴贴事件（LaowuMeme）—— 客户端 S2C 接收器
        // 服务端权威状态机广播 trigger/stop，客户端只收包驱动渲染与音频。

        ClientPlayNetworking.registerGlobalReceiver(LaowuMemeTriggerPayload.ID, (payload, context) -> {
            context.client().execute(() ->
                    top.csituka.youzaiworldcore.client.laowumeme.LaowuMemeClientState.get()
                            .onTrigger(payload.catAId(), payload.catBId(), payload.soundId(), payload.rollSign()));
        });
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: LaowuMemeTriggerPayload");

        ClientPlayNetworking.registerGlobalReceiver(LaowuMemeStopPayload.ID, (payload, context) -> {
            context.client().execute(() ->
                    top.csituka.youzaiworldcore.client.laowumeme.LaowuMemeClientState.get()
                            .onStop(payload.catAId(), payload.catBId()));
        });
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: LaowuMemeStopPayload");

        ClientPlayNetworking.registerGlobalReceiver(FunctionToggleSyncPayload.TYPE, (payload, context) -> {
            var map = new java.util.HashMap<String, Boolean>();
            map.put("ladder_extend_downward", payload.ladderExtendDownward());
            map.put("tool_info_overlay", payload.toolInfoOverlay());
            map.put("block_animation", payload.blockAnimation());
            map.put("crafting_sound", payload.craftingSound());
            map.put("item_sparkle", payload.itemSparkle());
            FunctionToggleClientState.update(map);
            DebugLogger.CLIENT.debug("ClientNetworking", "收到功能开关同步包");
        });
        DebugLogger.CLIENT.debug("ClientNetworking", "Registered receiver: FunctionToggleSyncPayload");

        DebugLogger.CLIENT.exiting("ClientNetworking", "initialize");
    }

    public static void sendDecomposePacket() {
        ClientPlayNetworking.send(new DecomposeItemPayload());
    }

    /**
     * 展示一条邮件系统反馈。
     * <p>
     * 邮件界面成功时在页内提示，失败时和管理菜单一起使用系统通知。
     * 界面未打开（例如通过 {@code /yzwc mail} 命令操作）时仍回落到聊天栏。
     * </p>
     *
     * @param client  客户端实例
     * @param message 反馈文本
     * @param success 是否为成功类消息（决定配色）
     */
    private static void notifyMailResult(net.minecraft.client.Minecraft client, String message, boolean success) {
        if (message == null || message.isBlank()) {
            return;
        }
        if (top.csituka.youzaiworldcore.client.screen.MailToast.isMailScreenOpen()
                || !success && client.gui.screen() instanceof MenuScreen) {
            top.csituka.youzaiworldcore.client.screen.MailToast.show(message, success);
            return;
        }
        if (client.player != null) {
            client.player.sendSystemMessage(
                    net.minecraft.network.chat.Component.literal((success ? "§a" : "§c") + message));
        }
    }
}
