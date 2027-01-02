package top.csituka.youzaiworldcore;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.FloatArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.api.EnvType;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.DimensionArgument;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.fabricmc.loader.api.FabricLoader;

import top.csituka.youzaiworldcore.data.TeleportAnchorManager;
import top.csituka.youzaiworldcore.account.command.AccountCommands;
import top.csituka.youzaiworldcore.account.data.AccountDataStorage;
import top.csituka.youzaiworldcore.afk.AfkManager;
import top.csituka.youzaiworldcore.afk.AfkTickHandler;
import top.csituka.youzaiworldcore.command.AfkCommand;
import top.csituka.youzaiworldcore.command.EventCommand;
import top.csituka.youzaiworldcore.command.FunctionCommand;
import top.csituka.youzaiworldcore.command.MailCommand;
import top.csituka.youzaiworldcore.command.ReloadCommand;
import top.csituka.youzaiworldcore.config.AfkConfig;
import top.csituka.youzaiworldcore.config.ApiModuleSettings;
import top.csituka.youzaiworldcore.config.ChatFormatSettings;
import top.csituka.youzaiworldcore.config.ChargedCreeperConfig;
import top.csituka.youzaiworldcore.config.CosmeticModuleSettings;
import top.csituka.youzaiworldcore.config.EndPortalConfig;
import top.csituka.youzaiworldcore.config.EventSettings;
import top.csituka.youzaiworldcore.config.GlobalSettings;
import top.csituka.youzaiworldcore.config.LaowuMemeConfig;
import top.csituka.youzaiworldcore.config.ModPaths;
import top.csituka.youzaiworldcore.config.ServerExternalSettings;
import top.csituka.youzaiworldcore.config.TempManager;
import top.csituka.youzaiworldcore.luckperms.LuckPermsHelper;
import top.csituka.youzaiworldcore.trialvault.TrialVaultConfig;
import top.csituka.youzaiworldcore.skill.AdventureLevelManager;
import top.csituka.youzaiworldcore.skill.AttributeManager;
import top.csituka.youzaiworldcore.skill.PlayerAttributeStorage;
import top.csituka.youzaiworldcore.util.DebugLogger;
import top.csituka.youzaiworldcore.mana.ManaTickHandler;
import top.csituka.youzaiworldcore.block.ModBlocks;
import top.csituka.youzaiworldcore.block.entity.ModBlockEntities;
import top.csituka.youzaiworldcore.command.TeleportAnchorCommand;
import top.csituka.youzaiworldcore.command.UpdateCommand;
import top.csituka.youzaiworldcore.update.UpdateChecker;
import top.csituka.youzaiworldcore.config.UpdateCheckerConfig;
import top.csituka.youzaiworldcore.update.UpdateResult;
import top.csituka.youzaiworldcore.component.ModDataComponents;
import top.csituka.youzaiworldcore.dimensionalinventories.DimensionPoolSettings;
import top.csituka.youzaiworldcore.dimensionalinventories.DimensionPoolManager;
import top.csituka.youzaiworldcore.dimensionalinventories.WorldPoolCommand;
import top.csituka.youzaiworldcore.damagenumber.DamageNumberHandler;
import top.csituka.youzaiworldcore.cosmetic.CosmeticManager;
import top.csituka.youzaiworldcore.respawn.InPlaceRespawnConfig;
import top.csituka.youzaiworldcore.entity.seat.ModSeatEntities;
import top.csituka.youzaiworldcore.entity.staff.ModStaffEntities;
import top.csituka.youzaiworldcore.entity.youzai.ModYouzaiMobs;
import top.csituka.youzaiworldcore.event.AnvilRepairHandler;
import top.csituka.youzaiworldcore.event.BoneMealSugarCaneHandler;
import top.csituka.youzaiworldcore.event.BoneMealSugarCaneDispenserBehavior;
import top.csituka.youzaiworldcore.event.ChargedCreeperHandler;
import top.csituka.youzaiworldcore.event.ChorusFruitDropHandler;
import top.csituka.youzaiworldcore.event.ConcretePowderSolidifyHandler;
import top.csituka.youzaiworldcore.event.DragonElytraDropHandler;
import top.csituka.youzaiworldcore.event.DoubleDoorsHandler;
import top.csituka.youzaiworldcore.event.EndPortalHandler;
import top.csituka.youzaiworldcore.event.FlyBeaconTickHandler;
import top.csituka.youzaiworldcore.event.LaowuMemeHandler;
import top.csituka.youzaiworldcore.event.SitHandler;
import top.csituka.youzaiworldcore.event.StonecutterDamageHandler;
import top.csituka.youzaiworldcore.event.TeleportAnchorInteractHandler;
import top.csituka.youzaiworldcore.event.VoidStaffTickHandler;
import top.csituka.youzaiworldcore.meteorite.MeteoriteHandler;
import top.csituka.youzaiworldcore.event.WardenDeathHandler;
import top.csituka.youzaiworldcore.event.DeathSoundHandler;
import top.csituka.youzaiworldcore.event.LadderExtendHandler;
import top.csituka.youzaiworldcore.event.CropXpHandler;
import top.csituka.youzaiworldcore.event.WitherSkullDropHandler;
import top.csituka.youzaiworldcore.event.TridentVoidHandler;
import top.csituka.youzaiworldcore.invisibility.InvisibilityManager;
import top.csituka.youzaiworldcore.invisibility.InvisibilityTickHandler;
import top.csituka.youzaiworldcore.item.ModCreativeModeTabs;
import top.csituka.youzaiworldcore.item.ModItems;
import top.csituka.youzaiworldcore.item.tool.YzChainMiningTool;
import top.csituka.youzaiworldcore.network.ModNetworking;
import top.csituka.youzaiworldcore.network.ModPayloadTypes;
import top.csituka.youzaiworldcore.network.OpenMenuPayload;
import top.csituka.youzaiworldcore.redstone.WirelessRedstoneNetwork;
import top.csituka.youzaiworldcore.sound.ModSoundEvents;
import top.csituka.youzaiworldcore.pet.command.PetCommand;
import top.csituka.youzaiworldcore.pet.event.PetEventHandlers;
import top.csituka.youzaiworldcore.screen.ModMenuTypes;
import top.csituka.youzaiworldcore.worldgen.CloudRingDistance;
import top.csituka.youzaiworldcore.worldgen.FloatingCloudFeature;
import top.csituka.youzaiworldcore.worldgen.NetherPlacementFilter;
import top.csituka.youzaiworldcore.worldgen.StructureFoundationProcessor;
import top.csituka.youzaiworldcore.worldgen.StructureLoot;
import top.csituka.youzaiworldcore.worldgen.VillageStructureInjector;
import top.csituka.youzaiworldcore.startup.StartupLoadingStatus;

import java.util.Collection;
import java.util.Set;

@SuppressWarnings("null")
public class YouzaiworldCore implements ModInitializer {

    public static final String MOD_ID = "youzaiworldcore";

    public static final DebugLogger.ModuleLogger LOGGER = DebugLogger.SERVER.module("YouzaiWorldCore");

    /** 模组启动 Logo（ASCII 艺术字） */
    public static final String LOGO = "-----------------------------------------------------------------------------------------\n"
            +
            "    __   __                   _    _    _            _     _    _____                \n" +
            "    \\ \\ / /                  (_)  | |  | |          | |   | |  /  __ \\               \n" +
            "     \\ V /___  _   _ ______ _ _   | |  | | ___  _ __| | __| |  | /  \\/ ___  _ __ ___ \n" +
            "      \\ // _ \\| | | |_  / _` | |  | |/\\| |/ _ \\| '__| |/ _` |  | |    / _ \\| '__/ _ \\\n" +
            "      | | (_) | |_| |/ / (_| | |  \\  /\\  / (_) | |  | | (_| |  | \\__/\\ (_) | | |  __/\n" +
            "      \\_/\\___/ \\__,_/___\\__,_|_|   \\/  \\/ \\___/|_|  |_|\\__,_|   \\____/\\___/|_|  \\___|\n" +
            "-----------------------------------------------------------------------------------------\n" +
            "Copyright © YouzaiWorldTeam 2026\n" +
            "Open source repository: https://github.com/Youzai-World-Team/YouzaiWorldCore";

    public static final ResourceKey<PlacedFeature> YZ_ORE_PLACED_KEY = ResourceKey.create(
            Registries.PLACED_FEATURE,
            Identifier.fromNamespaceAndPath(MOD_ID, "ore_yz"));

    public static final ResourceKey<PlacedFeature> RAW_YZ_BLOCK_PLACED_KEY = ResourceKey.create(
            Registries.PLACED_FEATURE,
            Identifier.fromNamespaceAndPath(MOD_ID, "ore_raw_yz_block"));

    /** 下界烈焰矿的放置特征，矿脉参数由数据包配置。 */
    public static final ResourceKey<PlacedFeature> FLAME_ORE_PLACED_KEY = ResourceKey.create(
            Registries.PLACED_FEATURE,
            Identifier.fromNamespaceAndPath(MOD_ID, "ore_flame"));

    /** 防止同一客户端多次进入世界时重复挂载服务端事件。 */
    private boolean serverInitialized;

    @Override
    public void onInitialize() {
        // ===== 公共注册必须在客户端和专用服务端都执行 =====
        // 客户端需要这些注册表对象来解析服务端同步过来的物品、方块、菜单和实体；
        // 专用服务端则在此基础上继续执行权威玩法、账户和 Api 初始化。
        initializeCommonRegistrations();
        StructureLoot.register();

        // 命令属于逻辑服务端；内置服务器运行在 CLIENT 物理环境，也必须注册。
        // INTEGRATED 命令树建立时才加载本地玩法，单纯连接远程服务器不读取本地服务端配置。
        CommandRegistrationCallback.EVENT.register((dispatcher, registryAccess, environment) -> {
            if (environment == Commands.CommandSelection.INTEGRATED) {
                initializeServer();
            }
            registerServerCommands(dispatcher, environment);
        });

        // Fabric 的 main 入口在两种物理环境都会调用。
        // 客户端启动时延迟本地服务端初始化；公网账户 / Api 仍仅在专用服务端启用。
        if (FabricLoader.getInstance().getEnvironmentType() != EnvType.SERVER) {
            DebugLogger.bootstrap().debug("YouzaiworldCore", "检测到客户端环境，已延迟内置服务器玩法初始化");
            return;
        }

        initializeServer();
    }

    /**
     * 初始化客户端与服务端共同需要的注册表内容。
     * <p>此方法禁止读取服务端配置、账户数据或调用 Api。</p>
     */
    private static void initializeCommonRegistrations() {
        DebugLogger.bootstrap().entering("YouzaiworldCore", "initializeCommonRegistrations");
        StartupLoadingStatus.beginPhase(StartupLoadingStatus.COMMON, 9);

        StartupLoadingStatus.beginStage("数据组件");
        DebugLogger.bootstrap().debug("YouzaiworldCore", "初始化数据组件...");
        ModDataComponents.initialize();
        StartupLoadingStatus.beginStage("方块");
        DebugLogger.bootstrap().debug("YouzaiworldCore", "初始化方块...");
        ModBlocks.initialize();
        DebugLogger.bootstrap().debug("YouzaiworldCore", "注册草床和避陨针的陨石保护兴趣点...");
        MeteoriteHandler.registerProtectionPois();
        DebugLogger.bootstrap().debug("YouzaiworldCore", "注册烈焰矿的下界生成条件...");
        NetherPlacementFilter.register();
        CloudRingDistance.register();
        FloatingCloudFeature.register();
        StructureFoundationProcessor.register();
        top.csituka.youzaiworldcore.realm.CloudGateStream.registerTicket();
        StartupLoadingStatus.beginStage("方块实体");
        DebugLogger.bootstrap().debug("YouzaiworldCore", "初始化方块实体...");
        ModBlockEntities.initialize();
        // 刷怪蛋在注册物品时就需要对应的实体类型。
        StartupLoadingStatus.beginStage("座椅、法杖与悠哉世界生物");
        DebugLogger.bootstrap().debug("YouzaiworldCore", "注册座椅实体...");
        ModSeatEntities.initialize();
        ModStaffEntities.initialize();
        ModYouzaiMobs.initialize();
        StartupLoadingStatus.beginStage("物品");
        DebugLogger.bootstrap().debug("YouzaiworldCore", "初始化物品...");
        ModItems.initialize();
        StartupLoadingStatus.beginStage("自定义音效");
        DebugLogger.bootstrap().debug("YouzaiworldCore", "初始化自定义 SoundEvent...");
        ModSoundEvents.initialize();
        StartupLoadingStatus.beginStage("创造模式标签页");
        DebugLogger.bootstrap().debug("YouzaiworldCore", "初始化创造模式标签页...");
        ModCreativeModeTabs.initialize();
        StartupLoadingStatus.beginStage("菜单类型");
        DebugLogger.bootstrap().debug("YouzaiworldCore", "初始化菜单类型...");
        ModMenuTypes.initialize();
        StartupLoadingStatus.beginStage("网络 Payload 类型");
        DebugLogger.bootstrap().debug("YouzaiworldCore", "初始化公共网络 Payload 类型...");
        ModPayloadTypes.initialize();
        top.csituka.youzaiworldcore.guidebook.GuideDefinitions.register();
        StartupLoadingStatus.completeStage();

        DebugLogger.bootstrap().exiting("YouzaiworldCore", "initializeCommonRegistrations");
    }

    /** 初始化逻辑服务端的玩法、配置与事件；每个进程仅挂载一次。 */
    private synchronized void initializeServer() {
        if (serverInitialized) {
            return;
        }
        serverInitialized = true;
        boolean dedicated = FabricLoader.getInstance().getEnvironmentType() == EnvType.SERVER;
        // ===== 建立服务端存放目录骨架（config / data / backup / temp） =====
        ModPaths.bootstrapServerLayout();

        // ===== 加载全局配置文件（yzwc/server/config/global_settings.json） =====
        // 必须最先执行：其余所有模块的配置都从这份文件的各自分节里读
        // 文件不存在（新开服）时会直接写出一份含全部模块默认值的完整配置
        GlobalSettings.load();

        // GlobalSettings.load 已将服务端核心日志设置原子应用到 SERVER 实例。

        // ===== 输出模组 Logo（启动后第一条输出） =====
        LOGGER.notice("\n{}", LOGO);

        DebugLogger.SERVER.entering("YouzaiworldCore", "onInitialize",
                "devMode=" + ServerExternalSettings.isDevModeEnabled() + ", logLevel=" + ServerExternalSettings.getLogLevel());

        // ===== 每次开服建立世界侧目录骨架，并清空缓存 / 临时目录（服务端侧 + 世界侧） =====
        ServerLifecycleEvents.SERVER_STARTING.register(server -> {
            ModPaths.bootstrapWorldLayout(server);
            TempManager.clearOnServerStart(server);
        });
        top.csituka.youzaiworldcore.backup.PlayerDataBackup.register();

        DebugLogger.SERVER.debug("YouzaiworldCore", "初始化无线红石网络索引...");
        WirelessRedstoneNetwork.initialize();
        DebugLogger.SERVER.debug("YouzaiworldCore", "初始化伤害跳字处理器...");
        DamageNumberHandler.initialize();
        DebugLogger.SERVER.debug("YouzaiworldCore", "初始化服务端网络接收器...");
        ModNetworking.initialize();
        top.csituka.youzaiworldcore.realm.CloudGateStream.initialize();
        top.csituka.youzaiworldcore.chat.privacy.ChatPrivacyServer.initialize();
        top.csituka.youzaiworldcore.dimension.DimensionManager.initialize();
        top.csituka.youzaiworldcore.guidebook.GuideBookManager.initialize();
        top.csituka.youzaiworldcore.netmusic.NetMusicServer.initialize();
        top.csituka.youzaiworldcore.map.MapServerManager.initialize();
        DebugLogger.SERVER.debug("YouzaiworldCore", "初始化混合正版 UUID 登录认证...");
        if (dedicated) {
            top.csituka.youzaiworldcore.account.OnlineUuidLoginManager.initialize();
            ServerLifecycleEvents.SERVER_STOPPING.register(
                    server -> top.csituka.youzaiworldcore.account.OnlineUuidLoginManager.shutdown());
        }
        if (dedicated) {
            initializeLuckPermsPlaceholders();
        }

        DebugLogger.SERVER.debug("YouzaiworldCore", "注册连锁采集事件...");
        YzChainMiningTool.registerChainMiningEvent();
        DebugLogger.SERVER.debug("YouzaiworldCore", "注册铁砧修复事件...");
        AnvilRepairHandler.register();
        DebugLogger.SERVER.debug("YouzaiworldCore", "注册坐姿交互事件...");
        SitHandler.register();
        DebugLogger.SERVER.debug("YouzaiworldCore", "注册传送锚点交互转发事件...");
        TeleportAnchorManager.register();
        TeleportAnchorInteractHandler.register();
        DebugLogger.SERVER.debug("YouzaiworldCore", "注册传送石蓄力打断事件...");
        top.csituka.youzaiworldcore.event.TeleportStoneChargeHandler.register();
        DebugLogger.SERVER.debug("YouzaiworldCore", "注册虚空法杖 Tick 事件...");
        VoidStaffTickHandler.register();
        DebugLogger.SERVER.debug("YouzaiworldCore", "注册主世界陨石坠落事件...");
        MeteoriteHandler.register();
        DebugLogger.SERVER.debug("YouzaiworldCore", "注册魔力恢复 Tick 事件...");
        ManaTickHandler.register();
        DebugLogger.SERVER.debug("YouzaiworldCore", "注册飞行信标 Tick 事件...");
        FlyBeaconTickHandler.register();
        DebugLogger.SERVER.debug("YouzaiworldCore", "注册切石机伤害 Tick 事件...");
        StonecutterDamageHandler.register();
        DebugLogger.SERVER.debug("YouzaiworldCore", "注册末影龙鞘翅掉落事件...");
        DragonElytraDropHandler.register();
        DebugLogger.SERVER.debug("YouzaiworldCore", "注册监守者战利品发放事件...");
        WardenDeathHandler.register();
        DebugLogger.SERVER.debug("YouzaiworldCore", "注册死亡音效与消息事件...");
        DeathSoundHandler.register();
        DebugLogger.SERVER.debug("YouzaiworldCore", "注册梯子向下延展事件...");
        LadderExtendHandler.register();
        DebugLogger.SERVER.debug("YouzaiworldCore", "注册农作物收获经验掉落事件...");
        CropXpHandler.register();
        DebugLogger.SERVER.debug("YouzaiworldCore", "注册凋零头颅必定掉落事件...");
        WitherSkullDropHandler.register();
        DebugLogger.SERVER.debug("YouzaiworldCore", "注册三叉戟虚空保护事件...");
        TridentVoidHandler.register();
        DebugLogger.SERVER.debug("YouzaiworldCore", "注册紫颂果就近掉落事件...");
        ChorusFruitDropHandler.register();
        DebugLogger.SERVER.debug("YouzaiworldCore", "加载天然带电苦力怕配置...");
        ChargedCreeperConfig.load();
        DebugLogger.SERVER.debug("YouzaiworldCore", "注册天然带电苦力怕事件...");
        ChargedCreeperHandler.register();

        DebugLogger.SERVER.debug("YouzaiworldCore", "加载全局事件开关配置...");
        EventSettings.load();

        DebugLogger.SERVER.debug("YouzaiworldCore", "加载聊天消息格式化配置...");
        ChatFormatSettings.load();

        // ===== 初始化 Tab 列表抬头 / 页脚定制（仿 Styled Player List 精简版，仅 Header/Footer） =====
        DebugLogger.SERVER.entering("YouzaiworldCore", "TabListSystem.init");
        InvisibilityManager.registerPlaceholders();
        top.csituka.youzaiworldcore.tablist.TabListManager.initialize();
        LOGGER.notice("Tab 列表抬头 / 页脚定制已初始化");
        DebugLogger.SERVER.exiting("YouzaiworldCore", "TabListSystem.init");

        // ===== 初始化侧边栏定制（仿 Styled Sidebars 精简版，计分板驱动） =====
        DebugLogger.SERVER.entering("YouzaiworldCore", "SidebarSystem.init");
        top.csituka.youzaiworldcore.sidebar.SidebarManager.initialize();
        LOGGER.notice("侧边栏定制已初始化");
        DebugLogger.SERVER.exiting("YouzaiworldCore", "SidebarSystem.init");

        // 玩家个人配置按 UUID 存在 yzwc/server/config/user_settings/ 下，按需惰性读取，无需在此预加载

        // ===== 初始化老吴贴贴事件（laowu meme 移植，全局开关由 /yzwc event laowu enable 控制） =====
        DebugLogger.SERVER.debug("YouzaiworldCore", "加载老吴贴贴事件配置...");
        LaowuMemeConfig.load();
        DebugLogger.SERVER.debug("YouzaiworldCore", "注册老吴贴贴事件状态机...");
        LaowuMemeHandler.register();

        // ===== 初始化试炼宝库无限领奖功能（参考 trial-chamber-time-removal，原生重写） =====
        DebugLogger.SERVER.debug("YouzaiworldCore", "加载试炼宝库无限领奖配置...");
        TrialVaultConfig.load();

        // ===== 初始化双开门功能（Double Doors，参考 Serilum 的 Double Doors 设计，原生实现，已精简为按玩家开关）
        // 玩家个人开关存在 user_settings/<UUID>.json 的 double_doors_module 分节，按需惰性读取
        DebugLogger.SERVER.debug("YouzaiworldCore", "初始化双开门处理器...");
        DoubleDoorsHandler.register();

        // ===== 初始化末地传送门功能（EndPortalRecipe 合并） =====
        DebugLogger.SERVER.entering("YouzaiworldCore", "EndPortalSystem.init");
        EndPortalConfig.load();
        EndPortalHandler.register();
        LOGGER.notice("末地传送门功能已初始化（可合成 / 可搬运 / 额外龙蛋）");
        DebugLogger.SERVER.exiting("YouzaiworldCore", "EndPortalSystem.init");

        DebugLogger.SERVER.entering("YouzaiworldCore", "AccountSystem.init");
        ApiModuleSettings.load();
        top.csituka.youzaiworldcore.chat.ChatArchive.initialize();
        if (dedicated) {
            AccountDataStorage.initialize();
            top.csituka.youzaiworldcore.title.TitleManager.initialize();
        }
        LOGGER.notice("账户系统已初始化");
        DebugLogger.SERVER.exiting("YouzaiworldCore", "AccountSystem.init");

        DebugLogger.SERVER.entering("YouzaiworldCore", "CosmeticSystem.init");
        CosmeticModuleSettings.load();
        if (dedicated) {
            CosmeticManager.initialize();
            ServerLifecycleEvents.SERVER_STOPPING.register(server -> CosmeticManager.shutdown());
        }
        LOGGER.notice("自定义皮肤与披风模块已初始化");
        DebugLogger.SERVER.exiting("YouzaiworldCore", "CosmeticSystem.init");

        DebugLogger.SERVER.entering("YouzaiworldCore", "AdventureLevelSystem.init");
        AdventureLevelManager.initialize();
        LOGGER.notice("冒险等级系统已初始化");
        DebugLogger.SERVER.exiting("YouzaiworldCore", "AdventureLevelSystem.init");

        DebugLogger.SERVER.entering("YouzaiworldCore", "AttributeSystem.init");
        ServerLifecycleEvents.SERVER_STARTING.register(server -> PlayerAttributeStorage.initialize());
        AttributeManager.initialize();
        LOGGER.notice("属性加点系统已初始化");
        DebugLogger.SERVER.exiting("YouzaiworldCore", "AttributeSystem.init");

        DebugLogger.SERVER.debug("YouzaiworldCore", "注册阳光修复附魔 Tick 事件...");
        top.csituka.youzaiworldcore.event.SunRepairHandler.register();
        DebugLogger.SERVER.debug("YouzaiWorldCore", "注册乐魂涡轮加速器 Tick 事件...");
        top.csituka.youzaiworldcore.event.HappyGhastTurboHandler.register();
        // ===== Raiyon 附魔移植处理器 =====
        DebugLogger.SERVER.debug("YouzaiworldCore", "注册吸血附魔事件...");
        top.csituka.youzaiworldcore.event.LeechingHandler.register();
        DebugLogger.SERVER.debug("YouzaiworldCore", "注册熔炼附魔事件...");
        top.csituka.youzaiworldcore.event.SmeltingHandler.register();
        DebugLogger.SERVER.debug("YouzaiWorldCore", "注册风之充能附魔 Tick 事件...");
        top.csituka.youzaiworldcore.event.WindChargeHandler.register();
        DebugLogger.SERVER.debug("YouzaiWorldCore", "注册弹跳附魔事件...");
        top.csituka.youzaiworldcore.event.BounceHandler.register();
        DebugLogger.SERVER.debug("YouzaiWorldCore", "注册怯懦附魔 Tick 事件...");
        top.csituka.youzaiworldcore.event.CowardiceHandler.register();
        DebugLogger.SERVER.debug("YouzaiWorldCore", "注册音速充能附魔事件...");
        top.csituka.youzaiworldcore.event.SonicChargeHandler.register();
        DebugLogger.SERVER.debug("YouzaiWorldCore", "注册流星猛击附魔事件...");
        top.csituka.youzaiworldcore.event.MeteorSmashHandler.register();

        DebugLogger.SERVER.debug("YouzaiworldCore", "注册甘蔗骨粉催熟事件...");
        BoneMealSugarCaneHandler.register();
        DebugLogger.SERVER.debug("YouzaiworldCore", "注册发射器骨粉催熟甘蔗行为...");
        BoneMealSugarCaneDispenserBehavior.register();

        DebugLogger.SERVER.debug("YouzaiworldCore", "注册混凝土粉末掉落物遇水固化事件...");
        ConcretePowderSolidifyHandler.initialize();
        ConcretePowderSolidifyHandler.register();

        DebugLogger.SERVER.debug("YouzaiworldCore", "注册矿物生成...");
        BiomeModifications.addFeature(
                BiomeSelectors.foundInOverworld(),
                GenerationStep.Decoration.UNDERGROUND_ORES,
                YZ_ORE_PLACED_KEY);

        BiomeModifications.addFeature(
                BiomeSelectors.foundInOverworld(),
                GenerationStep.Decoration.UNDERGROUND_ORES,
                RAW_YZ_BLOCK_PLACED_KEY);

        // 与原版下界金矿和下界石英矿使用相同的生成阶段。
        BiomeModifications.addFeature(
                BiomeSelectors.foundInTheNether(),
                GenerationStep.Decoration.UNDERGROUND_DECORATION,
                FLAME_ORE_PLACED_KEY);

        DebugLogger.SERVER.entering("YouzaiworldCore", "VillageStructureInjector.register");
        ServerLifecycleEvents.SERVER_STARTING
                .register(server -> VillageStructureInjector.inject(server.registryAccess()));
        LOGGER.notice("村庄传送锚点结构注入已注册");
        DebugLogger.SERVER.exiting("YouzaiworldCore", "VillageStructureInjector.register");

        DebugLogger.SERVER.entering("YouzaiworldCore", "UpdateChecker.init");
        UpdateCheckerConfig.load();
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            if (UpdateCheckerConfig.isEnabled() && UpdateCheckerConfig.isCheckOnStartupServer()) {
                DebugLogger.SERVER.debug("YouzaiworldCore", "服务器启动后异步检查更新...");
                UpdateChecker.checkAsync()
                        .thenAccept(YouzaiworldCore::youzaiworldcore$logUpdate);
            }
        });
        DebugLogger.SERVER.exiting("YouzaiworldCore", "UpdateChecker.init");

        DebugLogger.SERVER.entering("YouzaiworldCore", "InvisibilitySystem.init");
        InvisibilityTickHandler.register();
        ServerLifecycleEvents.SERVER_STARTING.register(server -> InvisibilityManager.clear());
        ServerLifecycleEvents.SERVER_STOPPED.register(server -> InvisibilityManager.clear());
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> {
            if (handler.getPlayer() instanceof ServerPlayer serverPlayer) {
                DebugLogger.SERVER.debug("YouzaiworldCore", "玩家断开连接: {}", serverPlayer.getName().getString());
                DimensionPoolManager.onPlayerDisconnect(serverPlayer);
                AfkManager.onDisconnect(serverPlayer);
                CosmeticManager.onPlayerDisconnect(serverPlayer);
            }
        });
        LOGGER.notice("隐身功能已初始化");
        DebugLogger.SERVER.exiting("YouzaiworldCore", "InvisibilitySystem.init");

        DebugLogger.SERVER.entering("YouzaiworldCore", "AfkSystem.init");
        AfkConfig.load();
        AfkTickHandler.register();
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            if (handler.getPlayer() instanceof ServerPlayer sp) {
                AfkManager.onJoin(sp, server.getTickCount());
                FunctionCommand.syncToClient(sp);
            }
        });
        LOGGER.notice("AFK 功能已初始化");
        DebugLogger.SERVER.exiting("YouzaiworldCore", "AfkSystem.init");

        DebugLogger.SERVER.entering("YouzaiworldCore", "DimensionPoolSystem.init");
        DimensionPoolSettings.load();
        LOGGER.notice("维度池系统已初始化");
        DebugLogger.SERVER.exiting("YouzaiworldCore", "DimensionPoolSystem.init");

        DebugLogger.SERVER.entering("YouzaiworldCore", "InPlaceRespawnSystem.init");
        InPlaceRespawnConfig.load();
        LOGGER.notice("原地重生系统已初始化");
        DebugLogger.SERVER.exiting("YouzaiworldCore", "InPlaceRespawnSystem.init");

        DebugLogger.SERVER.entering("YouzaiworldCore", "DimensionPoolEvents.register");
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) ->
                DimensionPoolManager.onPlayerJoin(handler.getPlayer()));
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(
                DimensionPoolManager::tickRecovery);
        net.fabricmc.fabric.api.entity.event.v1.ServerEntityLevelChangeEvents.AFTER_ENTITY_CHANGE_LEVEL.register(
                (originalEntity, newEntity, origin, destination) -> {
                    if (!(newEntity instanceof net.minecraft.server.level.ServerPlayer)) {
                        DimensionPoolManager.onNonPlayerEntityChangeDimension(originalEntity, newEntity, origin,
                                destination);
                    }
                });
        net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents.AFTER_RESPAWN.register(
                top.csituka.youzaiworldcore.dimensionalinventories.PoolRespawn::afterRespawn);
        LOGGER.notice("维度池事件已注册");
        DebugLogger.SERVER.exiting("YouzaiworldCore", "DimensionPoolEvents.register");

        // 配置在 global_settings.json 的 mail_module 分节；
        // 邮件正文与每玩家收件箱由 Api 服务端权威保存（见 mail/MailApiClient）
        DebugLogger.SERVER.entering("YouzaiworldCore", "MailSystem.init");
        top.csituka.youzaiworldcore.mail.MailSettings.initialize();
        LOGGER.notice("邮件系统已初始化");
        DebugLogger.SERVER.exiting("YouzaiworldCore", "MailSystem.init");

        // 服务端启动完成后清理「已过期且没有任何玩家星标过」的邮件
        ServerLifecycleEvents.SERVER_STARTED.register(
                server -> top.csituka.youzaiworldcore.mail.MailManager.purgeOnServerStart(server));
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
            var player = handler.getPlayer();
            if (player instanceof net.minecraft.server.level.ServerPlayer sp) {
                // 登录时异步拉取未读数并回推未读数 + 发布权限
                top.csituka.youzaiworldcore.mail.MailManager.refreshUnread(sp);
            }
        });
        // 周期性过期清理（默认 3000 tick = 约 2.5 分钟）+ 在线玩家未读徽标兜底刷新
        // 使用 int[] 作为可变计数器，避免每 tick 取模运算
        final int[] purgeCounter = {0};
        final int[] unreadCounter = {0};
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.START_SERVER_TICK.register(server -> {
            var mailSettings = top.csituka.youzaiworldcore.mail.MailSettings.get();
            int purgeInterval = mailSettings.getAutoPurgeIntervalTicks();
            if (purgeInterval > 0 && ++purgeCounter[0] >= purgeInterval) {
                purgeCounter[0] = 0;
                top.csituka.youzaiworldcore.mail.MailManager.purgeAsync(server);
            }
            // 后台通常通过 MCSM 命令即时拉取；这里处理命令发送失败或网络抖动的兜底校准
            int unreadInterval = mailSettings.getUnreadRefreshIntervalTicks();
            if (unreadInterval > 0 && ++unreadCounter[0] >= unreadInterval) {
                unreadCounter[0] = 0;
                top.csituka.youzaiworldcore.mail.MailManager.refreshUnreadForOnline(server);
            }
        });
        LOGGER.notice("邮件系统事件（启动清理 / 登录推送 / 过期清理 / 未读刷新）已注册");
        DebugLogger.SERVER.exiting("YouzaiworldCore", "MailSystem.events");

        DebugLogger.SERVER.entering("YouzaiworldCore", "PetModule.init");
        PetEventHandlers.register();
        LOGGER.notice("宠物模块已初始化");
        DebugLogger.SERVER.exiting("YouzaiworldCore", "PetModule.init");

        DebugLogger.SERVER.entering("YouzaiworldCore", "StatsModule.init");
        top.csituka.youzaiworldcore.status.StatsManager.initialize();
        LOGGER.notice("统计模块已初始化");
        DebugLogger.SERVER.exiting("YouzaiworldCore", "StatsModule.init");
        DebugLogger.SERVER.notice("YouzaiworldCore", "服务端核心初始化完成，诊断日志级别={}", ServerExternalSettings.getLogLevel());
        DebugLogger.SERVER.exiting("YouzaiworldCore", "onInitialize",
                "devMode=" + ServerExternalSettings.isDevModeEnabled() + ", logLevel=" + ServerExternalSettings.getLogLevel());
    }

    /** 注册玩法命令，并按环境启用专用服务器的账户命令。 */
    private static void registerServerCommands(CommandDispatcher<CommandSourceStack> dispatcher,
                                               Commands.CommandSelection environment) {
        top.csituka.youzaiworldcore.backup.BackupCommand.register(dispatcher);
        top.csituka.youzaiworldcore.command.MapCommand.register(dispatcher);
        DebugLogger.SERVER.debug("YouzaiworldCore", "注册命令: WorldPoolCommand");
        WorldPoolCommand.register(dispatcher);
        top.csituka.youzaiworldcore.dimension.DimensionCommand.register(dispatcher);
        top.csituka.youzaiworldcore.guidebook.GuideBookCommand.register(dispatcher);
        top.csituka.youzaiworldcore.netmusic.NetMusicServerCommand.register(dispatcher);

        dispatcher.register(Commands.literal("yzwc")
                // === teleport_world ===
                .then(Commands.literal("teleport_world")
                        .requires(source -> LuckPermsHelper.checkPermission(source,
                                LuckPermsHelper.PERMISSION_TELEPORT_WORLD, Commands.LEVEL_ADMINS))
                        .then(Commands.argument("targets", EntityArgument.players())
                                .then(Commands.argument("dimension", DimensionArgument.dimension())
                                        .executes(context -> executeTeleportWorld(
                                                context.getSource(),
                                                EntityArgument.getPlayers(context, "targets"),
                                                DimensionArgument.getDimension(context, "dimension"),
                                                0, 100, 0, 90.0f, 0.0f))
                                        .then(Commands.argument("x", IntegerArgumentType.integer())
                                                .executes(context -> executeTeleportWorld(
                                                        context.getSource(),
                                                        EntityArgument.getPlayers(context, "targets"),
                                                        DimensionArgument.getDimension(context, "dimension"),
                                                        IntegerArgumentType.getInteger(context, "x"),
                                                        100, 0, 90.0f, 0.0f))
                                                .then(Commands.argument("y", IntegerArgumentType.integer())
                                                        .executes(context -> executeTeleportWorld(
                                                                context.getSource(),
                                                                EntityArgument.getPlayers(context, "targets"),
                                                                DimensionArgument.getDimension(context,
                                                                        "dimension"),
                                                                IntegerArgumentType.getInteger(context, "x"),
                                                                IntegerArgumentType.getInteger(context, "y"),
                                                                0, 90.0f, 0.0f))
                                                        .then(Commands.argument("z", IntegerArgumentType.integer())
                                                                .executes(context -> executeTeleportWorld(
                                                                        context.getSource(),
                                                                        EntityArgument.getPlayers(context,
                                                                                "targets"),
                                                                        DimensionArgument.getDimension(context,
                                                                                "dimension"),
                                                                        IntegerArgumentType.getInteger(context,
                                                                                "x"),
                                                                        IntegerArgumentType.getInteger(context,
                                                                                "y"),
                                                                        IntegerArgumentType.getInteger(context,
                                                                                "z"),
                                                                        90.0f, 0.0f))
                                                                .then(Commands
                                                                        .argument("yRot",
                                                                                FloatArgumentType.floatArg(-180.0f,
                                                                                        180.0f))
                                                                        .executes(context -> executeTeleportWorld(
                                                                                context.getSource(),
                                                                                EntityArgument.getPlayers(context,
                                                                                        "targets"),
                                                                                DimensionArgument.getDimension(
                                                                                        context, "dimension"),
                                                                                IntegerArgumentType
                                                                                        .getInteger(context, "x"),
                                                                                IntegerArgumentType
                                                                                        .getInteger(context, "y"),
                                                                                IntegerArgumentType
                                                                                        .getInteger(context, "z"),
                                                                                FloatArgumentType.getFloat(context,
                                                                                        "yRot"),
                                                                                0.0f))
                                                                        .then(Commands
                                                                                .argument("xRot",
                                                                                        FloatArgumentType.floatArg(
                                                                                                -90.0f, 90.0f))
                                                                                .executes(
                                                                                        context -> executeTeleportWorld(
                                                                                                context.getSource(),
                                                                                                EntityArgument
                                                                                                        .getPlayers(
                                                                                                                context,
                                                                                                                "targets"),
                                                                                                DimensionArgument
                                                                                                        .getDimension(
                                                                                                                context,
                                                                                                                "dimension"),
                                                                                                IntegerArgumentType
                                                                                                        .getInteger(
                                                                                                                context,
                                                                                                                "x"),
                                                                                                IntegerArgumentType
                                                                                                        .getInteger(
                                                                                                                context,
                                                                                                                "y"),
                                                                                                IntegerArgumentType
                                                                                                        .getInteger(
                                                                                                                context,
                                                                                                                "z"),
                                                                                                FloatArgumentType
                                                                                                        .getFloat(
                                                                                                                context,
                                                                                                                "yRot"),
                                                                                                FloatArgumentType
                                                                                                        .getFloat(
                                                                                                                context,
                                                                                                                "xRot")))))))))))
                // === open_menu ===
                .then(Commands.literal("open_menu")
                        .requires(source -> LuckPermsHelper.checkPermission(source,
                                LuckPermsHelper.PERMISSION_OPEN_MENU, Commands.LEVEL_ADMINS))
                        .then(Commands.argument("menu_name", StringArgumentType.word())
                                .executes(context -> executeOpenMenu(
                                        context.getSource(),
                                        StringArgumentType.getString(context, "menu_name"),
                                        context.getSource().getPlayerOrException()))
                                .then(Commands.argument("target", EntityArgument.player())
                                        .executes(context -> executeOpenMenu(
                                                context.getSource(),
                                                StringArgumentType.getString(context, "menu_name"),
                                                EntityArgument.getPlayer(context, "target"))))))
                .executes(context -> {
                    DebugLogger.SERVER.debug("YouzaiworldCore", "执行 /yzwc 根命令 (hello)");
                    context.getSource().sendSuccess(
                            () -> Component.translatable("youzaiworldcore.message.command.hello_world"), false);
                    return 1;
                }));

        DebugLogger.SERVER.debug("YouzaiworldCore", "注册命令: AccountCommands");
        AccountCommands.register(dispatcher, environment);

        DebugLogger.SERVER.debug("YouzaiworldCore", "注册命令: ReloadCommand");
        ReloadCommand.register(dispatcher);

        DebugLogger.SERVER.debug("YouzaiworldCore", "注册命令: TeleportAnchorCommand");
        TeleportAnchorCommand.register(dispatcher);

        DebugLogger.SERVER.debug("YouzaiworldCore", "注册命令: TpaCommand");
        top.csituka.youzaiworldcore.command.TpaCommand.register(dispatcher);

        DebugLogger.SERVER.debug("YouzaiworldCore", "注册命令: EventCommand");
        EventCommand.register(dispatcher);

        DebugLogger.SERVER.debug("YouzaiworldCore", "注册命令: FunctionCommand");
        FunctionCommand.register(dispatcher);

        DebugLogger.SERVER.debug("YouzaiworldCore", "注册命令: UpdateCommand");
        UpdateCommand.register(dispatcher);

        DebugLogger.SERVER.debug("YouzaiworldCore", "注册命令: MailCommand");
        MailCommand.register(dispatcher);

        DebugLogger.SERVER.debug("YouzaiworldCore", "注册命令: PetCommand");
        PetCommand.register(dispatcher);

        DebugLogger.SERVER.debug("YouzaiworldCore", "注册命令: AfkCommand");
        AfkCommand.register(dispatcher);

        DebugLogger.SERVER.debug("YouzaiworldCore", "注册命令: LevelManagerCommand");
        top.csituka.youzaiworldcore.command.LevelManagerCommand.register(dispatcher);

        DebugLogger.SERVER.debug("YouzaiworldCore", "所有 /yzwc 命令注册完成");
    }

    /**
     * 仅在 LuckPerms 已安装时加载可选的 Placeholder 集成。
     * <p>
     * LuckPerms API 是 {@code compileOnly} 依赖；不能在未安装 LuckPerms 的服务端，
     * 或客户端环境中通过直接类引用触发其类解析。
     * </p>
     */
    private static void initializeLuckPermsPlaceholders() {
        if (!FabricLoader.getInstance().isModLoaded("luckperms")) {
            DebugLogger.SERVER.debug("YouzaiworldCore", "未检测到 LuckPerms，跳过 Placeholder 集成");
            return;
        }

        DebugLogger.SERVER.debug("YouzaiworldCore", "注册 LuckPerms Placeholder 服务端入口...");
        try {
            Class<?> entrypoint = Class.forName(
                    "top.csituka.youzaiworldcore.placeholders.LuckPermsFabricPlaceholders",
                    true,
                    YouzaiworldCore.class.getClassLoader());
            entrypoint.getMethod("initialize").invoke(null);
        } catch (ReflectiveOperationException | LinkageError | SecurityException e) {
            // 可选集成失败不能阻止核心服务端启动。
            DebugLogger.SERVER.exception("YouzaiworldCore", "加载 LuckPerms Placeholder 集成", e);
        }
    }

    // ==================== 命令执行方法 ====================

    private static int executeTeleportWorld(
            CommandSourceStack source,
            Collection<ServerPlayer> players,
            ServerLevel dimension,
            int x, int y, int z,
            float yRot, float xRot) {
        Identifier dimensionId = dimension.dimension().identifier();
        DebugLogger.SERVER.entering("YouzaiworldCore", "executeTeleportWorld",
                "source=" + source.getTextName() + ", targets=" + players.size()
                        + ", dim=" + dimensionId + ", pos=" + x + "," + y + "," + z);

        int count = 0;

        for (ServerPlayer player : players) {
            DebugLogger.SERVER.debug("YouzaiworldCore", "传送玩家 {} 到维度 {} 坐标 ({}, {}, {})", player.getName().getString(), dimensionId, x, y, z);
            player.teleportTo(dimension, x + 0.5, y, z + 0.5, Set.of(), yRot, xRot, true);
            count++;
        }

        final int finalCount = count;
        source.sendSuccess(() -> Component.translatable("youzaiworldcore.message.command.teleport_success",
                finalCount, dimensionId.toString(), x, y, z),
                true);

        DebugLogger.SERVER.exiting("YouzaiworldCore", "executeTeleportWorld", "count=" + count);
        return finalCount;
    }

    private static int executeOpenMenu(CommandSourceStack source, String menuName, ServerPlayer player) {
        DebugLogger.SERVER.entering("YouzaiworldCore", "executeOpenMenu",
                "source=" + source.getTextName() + ", menu=" + menuName + ", player=" + player.getName().getString());

        if (!menuName.equals("main") && !menuName.equals("switch_world")
                && !menuName.equals("settings") && !menuName.equals("about_me")) {
            DebugLogger.SERVER.branch("YouzaiworldCore", "验证菜单名称是否有效", false,
                    "未知菜单: " + menuName);
            source.sendFailure(Component.translatable("youzaiworldcore.message.command.unknown_menu", menuName));
            return 0;
        }
        DebugLogger.SERVER.branch("YouzaiworldCore", "验证菜单名称是否有效", true, menuName);

        ServerPlayNetworking.send(player, new OpenMenuPayload(menuName));
        DebugLogger.SERVER.debug("YouzaiworldCore", "已向玩家 {} 发送打开菜单 {} 的数据包", player.getName().getString(), menuName);

        source.sendSuccess(() -> Component.translatable("youzaiworldcore.message.command.open_menu_success",
                player.getName().getString(), menuName),
                true);

        DebugLogger.SERVER.exiting("YouzaiworldCore", "executeOpenMenu", "success");
        return 1;
    }

    // ==================== 更新检查：控制台日志 ====================

    /**
     * 将更新检查结果输出到服务端控制台。
     * <ul>
     * <li>失败：仅记录调试日志（静默降级，不影响服务器）</li>
     * <li>无更新：调试日志记录已是最新</li>
     * <li>有更新：输出带边框横幅；强制更新使用 WARN 级别，普通更新使用 INFO 级别</li>
     * </ul>
     */
    private static void youzaiworldcore$logUpdate(UpdateResult result) {
        if (result == null) {
            return;
        }
        if (result.errorMessage() != null) {
            DebugLogger.SERVER.warn("YouzaiworldCore", "更新检查失败: {}", result.errorMessage());
            return;
        }
        if (!result.updateAvailable()) {
            DebugLogger.SERVER.debug("YouzaiworldCore", "更新检查完成：已是最新版本 ({})", result.currentVersion());
            return;
        }

        String border = "========================================";
        if (result.forcedUpdate()) {
            LOGGER.warn(border);
            LOGGER.warn("[强制更新] 发现新版本: {} -> {} ({})",
                    result.currentVersion(), result.latestVersion(), result.latestType());
        } else {
            LOGGER.notice(border);
            LOGGER.notice("发现新版本: {} -> {} ({})",
                    result.currentVersion(), result.latestVersion(), result.latestType());
        }

        if (result.releaseDate() != null && !result.releaseDate().isEmpty()) {
            LOGGER.notice("发布时间: {} {}", result.releaseDate(),
                    result.releaseTime() == null ? "" : result.releaseTime());
        }
        if (result.changelog() != null) {
            for (String line : result.changelog()) {
                LOGGER.notice("  - {}", line);
            }
        }
        LOGGER.notice("下载地址: {}", result.downloadUrl());

        if (result.forcedUpdate()) {
            LOGGER.warn(border);
        } else {
            LOGGER.notice(border);
        }
    }
}
