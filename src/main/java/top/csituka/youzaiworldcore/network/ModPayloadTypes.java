package top.csituka.youzaiworldcore.network;

import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import top.csituka.youzaiworldcore.netmusic.NetMusicPackets;
import top.csituka.youzaiworldcore.netmusic.NetMusicMenuPackets;
import top.csituka.youzaiworldcore.dimensionalinventories.WorldPoolTeleportPayload;
import top.csituka.youzaiworldcore.util.DebugLogger;

/**
 * 注册客户端与服务端共同使用的网络 Payload 编解码类型。
 * <p>
 * 本类只依赖 Payload record，不注册任何服务端接收器，也不读取账户、邮件或 Api 配置。
 * 因此物理客户端可以安全加载本类，而不会触发服务端权威逻辑。
 * </p>
 */
public final class ModPayloadTypes {

        private static final String MODULE = "ModPayloadTypes";

        private ModPayloadTypes() {
        }

        @SuppressWarnings("null")
        public static void initialize() {
                PayloadTypeRegistry.serverboundPlay().register(ChatPrivacyPayload.ID, ChatPrivacyPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(ChatPrivacyPayload.ID, ChatPrivacyPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(ChatChannelPayload.ID, ChatChannelPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(DimensionsPayload.ID, DimensionsPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(CloudGatePackets.Watch.ID, CloudGatePackets.Watch.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(CloudGatePackets.View.ID, CloudGatePackets.View.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(CloudGatePackets.Column.ID, CloudGatePackets.Column.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(GuideBookPackets.Action.ID, GuideBookPackets.Action.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(GuideBookPackets.Snapshot.ID, GuideBookPackets.Snapshot.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(ChatLocalRecordPayload.ID, ChatLocalRecordPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(NetMusicMenuPackets.Request.ID, NetMusicMenuPackets.Request.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(NetMusicMenuPackets.Reply.ID, NetMusicMenuPackets.Reply.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(NetMusicMenuPackets.PlayerPickerRequest.ID,
                        NetMusicMenuPackets.PlayerPickerRequest.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(NetMusicMenuPackets.PlayerPickerReply.ID,
                        NetMusicMenuPackets.PlayerPickerReply.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(NetMusicPackets.QueuePart.ID, NetMusicPackets.QueuePart.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(NetMusicPackets.InviteReply.ID, NetMusicPackets.InviteReply.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(NetMusicPackets.State.ID, NetMusicPackets.State.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(NetMusicPackets.Invite.ID, NetMusicPackets.Invite.STREAM_CODEC);
                DebugLogger.bootstrap().entering(MODULE, "initialize");

                // ===== C2S =====
                PayloadTypeRegistry.serverboundPlay().register(WorldPoolMenuRequestPayload.ID, WorldPoolMenuRequestPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(WorldPoolMenuStatePayload.ID, WorldPoolMenuStatePayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(WorldPoolTeleportResultPayload.ID, WorldPoolTeleportResultPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(AdminMenuRequestPayload.ID, AdminMenuRequestPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(AdminMenuStatePayload.ID, AdminMenuStatePayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(PermissionEditorRequestPayload.ID, PermissionEditorRequestPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(PermissionEditorStatePayload.ID, PermissionEditorStatePayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(AdminEventRequestPayload.ID, AdminEventRequestPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(AdminEventStatePayload.ID, AdminEventStatePayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(MapViewRequestPayload.ID, MapViewRequestPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(MapActionPayload.ID, MapActionPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(MapSessionPayload.ID, MapSessionPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(MapTilePayload.ID, MapTilePayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(MapWaypointsPayload.ID, MapWaypointsPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(MapLivePayload.ID, MapLivePayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(MapSocialPayload.ID, MapSocialPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(MapSocialPayload.ID, MapSocialPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(MapMobQueryPayload.ID, MapMobQueryPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(MapMobSnapshotPayload.ID, MapMobSnapshotPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(MapActionResultPayload.ID, MapActionResultPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(DecomposeItemPayload.ID,
                                DecomposeItemPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(AuthRequestPayload.ID, AuthRequestPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(
                                RegistrationEmailRequestPayload.ID, RegistrationEmailRequestPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(
                                PasswordResetRequestPayload.ID, PasswordResetRequestPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(
                                AccountManagementRequestPayload.ID, AccountManagementRequestPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(FlyBeaconActivePayload.ID,
                                FlyBeaconActivePayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(WorldPoolTeleportPayload.ID,
                                WorldPoolTeleportPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(
                                InPlaceRespawnRequestPayload.ID, InPlaceRespawnRequestPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(
                                TpaResponsePayload.ID, TpaResponsePayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(LargeSignSetTextPayload.TYPE,
                                LargeSignSetTextPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(
                                WirelessRedstoneSetChannelPayload.TYPE, WirelessRedstoneSetChannelPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(
                                TeleportAnchorTeleportPayload.TYPE, TeleportAnchorTeleportPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(
                                TeleportAnchorDeletePayload.TYPE, TeleportAnchorDeletePayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(
                                TeleportAnchorRenamePayload.TYPE, TeleportAnchorRenamePayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(
                                TeleportAnchorActivatePayload.TYPE, TeleportAnchorActivatePayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(
                                TeleportAnchorReorderPayload.TYPE, TeleportAnchorReorderPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(DoubleDoorsTogglePayload.ID,
                                DoubleDoorsTogglePayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(PlayerSettingsRequestPayload.ID,
                                PlayerSettingsRequestPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(PlayerSettingsStatePayload.ID,
                                PlayerSettingsStatePayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(InvisibilityPayload.ID,
                                InvisibilityPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(PetMenuRequestPayload.ID, PetMenuRequestPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(PetMenuStatePayload.ID, PetMenuStatePayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(PetCommandPayload.ID, PetCommandPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(TrinketInteractPayload.ID,
                                TrinketInteractPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(InventoryCollectPayload.ID,
                                InventoryCollectPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(AfkHeartbeatPayload.ID,
                                AfkHeartbeatPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(CosmeticUploadPayload.ID,
                                CosmeticUploadPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(CosmeticRequestPayload.ID,
                                CosmeticRequestPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(MojangProfileRequestPayload.ID,
                                MojangProfileRequestPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(AttributeUpgradeResultPayload.ID, AttributeUpgradeResultPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(AttributeUpgradePayload.TYPE,
                                AttributeUpgradePayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(MailComposeOpenPayload.ID,
                                MailComposeOpenPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(MailOpenPayload.ID, MailOpenPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(
                                MailSentListRequestPayload.ID, MailSentListRequestPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(MailRecallPayload.ID, MailRecallPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(MailPurgePayload.ID, MailPurgePayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(MailListRequestPayload.ID,
                                MailListRequestPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(MailFetchPayload.ID, MailFetchPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(MailActionPayload.ID, MailActionPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(MailAdminSendPayload.ID,
                                MailAdminSendPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(MailAdminEditPayload.ID,
                                MailAdminEditPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(
                                MailPlayerListRequestPayload.ID, MailPlayerListRequestPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(
                                TitleStateRequestPayload.ID, TitleStateRequestPayload.STREAM_CODEC);
                PayloadTypeRegistry.serverboundPlay().register(TitleEquipPayload.ID, TitleEquipPayload.STREAM_CODEC);

                // ===== S2C =====
                PayloadTypeRegistry.clientboundPlay().register(OpenMenuPayload.ID, OpenMenuPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(ManaSyncPayload.ID, ManaSyncPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(OpenAuthScreenPayload.ID,
                                OpenAuthScreenPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(
                                RegistrationEmailStatePayload.ID, RegistrationEmailStatePayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(
                                PasswordResetStatePayload.ID, PasswordResetStatePayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(
                                AccountManagementStatePayload.ID, AccountManagementStatePayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(
                                InPlaceRespawnInfoPayload.ID, InPlaceRespawnInfoPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(
                                InPlaceRespawnResultPayload.ID, InPlaceRespawnResultPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(
                                TpaRequestPayload.ID, TpaRequestPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(
                                TeleportAnchorListPayload.TYPE, TeleportAnchorListPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(
                                TeleportAnchorOpenNamePayload.TYPE, TeleportAnchorOpenNamePayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(
                                LargeSignOpenEditPayload.TYPE, LargeSignOpenEditPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(
                                WirelessRedstoneOpenChannelPayload.TYPE,
                                WirelessRedstoneOpenChannelPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(
                                TeleportStoneInterruptPayload.TYPE, TeleportStoneInterruptPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(LevelExpSyncPayload.ID,
                                LevelExpSyncPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(DamageNumberPayload.ID,
                                DamageNumberPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(AfkStatePayload.ID,
                                AfkStatePayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(
                                FunctionToggleSyncPayload.TYPE, FunctionToggleSyncPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(
                                LaowuMemeTriggerPayload.ID, LaowuMemeTriggerPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(LaowuMemeStopPayload.ID,
                                LaowuMemeStopPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(CosmeticReadyPayload.ID,
                                CosmeticReadyPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(MojangAuthChallengePayload.ID,
                                MojangAuthChallengePayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(CosmeticInfoPayload.ID,
                                CosmeticInfoPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(CosmeticDataPayload.ID,
                                CosmeticDataPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(MojangSkinPayload.ID,
                                MojangSkinPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(
                                CosmeticUploadResultPayload.ID, CosmeticUploadResultPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(AttributeSyncPayload.TYPE,
                                AttributeSyncPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(OpenMailComposePayload.ID,
                                OpenMailComposePayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(MailListPayload.ID, MailListPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(MailSentListPayload.ID,
                                MailSentListPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(MailUpdatePayload.ID, MailUpdatePayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(MailOpResultPayload.ID,
                                MailOpResultPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(MailUnreadCountPayload.ID,
                                MailUnreadCountPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(MailPlayerListPayload.ID,
                                MailPlayerListPayload.STREAM_CODEC);
                PayloadTypeRegistry.clientboundPlay().register(TitleStatePayload.ID, TitleStatePayload.STREAM_CODEC);

                DebugLogger.bootstrap().debug(MODULE, "全部网络 Payload 类型已注册");
                DebugLogger.bootstrap().exiting(MODULE, "initialize");
        }
}
