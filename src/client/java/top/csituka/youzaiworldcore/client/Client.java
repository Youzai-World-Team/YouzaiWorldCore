package top.csituka.youzaiworldcore.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderers;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.MenuScreens;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.world.entity.EntityTypes;
import org.lwjgl.sdl.SDLPixels;
import org.lwjgl.sdl.SDLSurface;
import org.lwjgl.sdl.SDLVideo;
import org.lwjgl.sdl.SDL_Surface;
import org.lwjgl.system.MemoryUtil;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.nio.ByteBuffer;
import top.csituka.youzaiworldcore.client.hud.ManaHudRenderer;
import top.csituka.youzaiworldcore.client.hud.AdventureLevelHudRenderer;
import top.csituka.youzaiworldcore.client.hud.ScoreboardSidebarRenderer;
import top.csituka.youzaiworldcore.client.pickup.AddEntriesHandler;
import top.csituka.youzaiworldcore.client.pickup.DrawEntriesHandler;
import top.csituka.youzaiworldcore.block.entity.ModBlockEntities;
import top.csituka.youzaiworldcore.client.renderer.block.FlyBeaconBlockEntityRenderer;
import top.csituka.youzaiworldcore.client.renderer.block.TeleportAnchorBlockEntityRenderer;
import top.csituka.youzaiworldcore.client.renderer.block.DuplicateBlockEntityRenderer;
import top.csituka.youzaiworldcore.client.renderer.block.LargeSignBlockEntityRenderer;
import top.csituka.youzaiworldcore.client.renderer.staff.TextStaffProjectileRenderer;
import top.csituka.youzaiworldcore.client.renderer.youzai.YouzaiMobRenderer;
import top.csituka.youzaiworldcore.entity.staff.ModStaffEntities;
import top.csituka.youzaiworldcore.client.resource.ItemModelDefinitionValidator;
import top.csituka.youzaiworldcore.client.screen.block.DecompositionTableScreen;
import top.csituka.youzaiworldcore.client.screen.block.FlyBeaconScreen;
import top.csituka.youzaiworldcore.client.screen.MenuScreen;
import top.csituka.youzaiworldcore.client.screen.WelcomeGuideScreen;
import top.csituka.youzaiworldcore.client.screen.element.MainMenuElements;
import top.csituka.youzaiworldcore.update.UpdateChecker;
import top.csituka.youzaiworldcore.client.config.ClientUpdateCheckerConfig;
import top.csituka.youzaiworldcore.client.update.ClientUpdateState;
import top.csituka.youzaiworldcore.screen.ModMenuTypes;
import top.csituka.youzaiworldcore.util.DebugLogger;
import top.csituka.youzaiworldcore.client.effect.TeleportFovEffect;
import top.csituka.youzaiworldcore.enchlevellangpatch.impl.LangPatchImpl;
import top.csituka.youzaiworldcore.highlightitem.HighlightItemClient;
import top.csituka.youzaiworldcore.itemborder.ItemBorderClient;
import top.csituka.youzaiworldcore.anviluses.AnvilUsesClient;
import top.csituka.youzaiworldcore.command.DoubleDoorsClientCommand;
import top.csituka.youzaiworldcore.command.InvisibilityClientCommand;
import top.csituka.youzaiworldcore.command.PetClientCommand;
import top.csituka.youzaiworldcore.client.config.ConfigIOManager;
import top.csituka.youzaiworldcore.client.laowumeme.geo.LaowuCatRenderer;
import top.csituka.youzaiworldcore.client.hud.ToolInfoOverlay;
import top.csituka.youzaiworldcore.client.event.MemePaintingClickHandler;
import top.csituka.youzaiworldcore.client.particle.BlockAnimationRenderer;
import top.csituka.youzaiworldcore.client.particle.ItemSparkleRenderer;
import top.csituka.youzaiworldcore.client.render.DamageNumberRenderer;
import top.csituka.youzaiworldcore.client.cosmetic.CosmeticClientManager;
import top.csituka.youzaiworldcore.startup.StartupLoadingStatus;

public class Client implements ClientModInitializer {

    private static boolean wasPressed = false;
    private static boolean windowIconSet = false;

    @SuppressWarnings({ "null", "deprecation" })
    @Override
    public void onInitializeClient() {
        DebugLogger.CLIENT.entering("Client", "onInitializeClient");
        StartupLoadingStatus.beginPhase(StartupLoadingStatus.CLIENT, 29);

        StartupLoadingStatus.beginStage("客户端全局配置");
        // 加载客户端全局配置（yzwc/client/global_settings.json）
        // 必须最先执行：其余所有客户端模块的配置都从这份文件的各自分节里读
        // 文件不存在（首次安装）时会直接写出一份含全部模块默认值的完整配置
        top.csituka.youzaiworldcore.client.config.ClientGlobalSettings.load();
        top.csituka.youzaiworldcore.client.chat.ChatPrivacyClient.initialize();

        StartupLoadingStatus.beginStage("配置恢复检查");
        // 配置文件导入崩溃自愈：检测并恢复孤立的 config_bak_* 备份
        DebugLogger.CLIENT.debug("Client", "检查上次导入中断后的配置恢复...");
        ConfigIOManager.recoverIfNeeded(Minecraft.getInstance().gameDirectory);

        StartupLoadingStatus.beginStage("客户端 Tick 事件");
        DebugLogger.CLIENT.debug("Client", "注册客户端 Tick 事件...");
        ClientTickEvents.END_CLIENT_TICK.register(this::onClientTick);
        ClientPlayConnectionEvents.JOIN.register((handler, sender, client) ->
                top.csituka.youzaiworldcore.client.afk.AfkInputTracker.reset());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
                top.csituka.youzaiworldcore.client.afk.AfkInputTracker.reset());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, client) ->
                top.csituka.youzaiworldcore.client.guidebook.GuideBookClient.clear());

        StartupLoadingStatus.beginStage("基础 HUD 渲染");
        DebugLogger.CLIENT.debug("Client", "注册魔力条 HUD 渲染...");
        ManaHudRenderer.register();
        DebugLogger.CLIENT.debug("Client", "注册冒险等级 HUD 渲染...");
        AdventureLevelHudRenderer.register();
        DebugLogger.CLIENT.debug("Client", "初始化伤害跳字渲染器...");
        DamageNumberRenderer.initialize();

        StartupLoadingStatus.beginStage("拾取通知系统");
        DebugLogger.CLIENT.debug("Client", "初始化拾取通知系统...");
        DrawEntriesHandler.INSTANCE.setEnabled(true);
        DebugLogger.CLIENT.debug("Client", "拾取通知系统已初始化");

        StartupLoadingStatus.beginStage("方块实体渲染器");
        DebugLogger.CLIENT.debug("Client", "注册飞行信标方块实体渲染器...");
        BlockEntityRenderers.register(ModBlockEntities.FLY_BEACON, FlyBeaconBlockEntityRenderer::new);
        DebugLogger.CLIENT.debug("Client", "注册传送锚点方块实体渲染器...");
        BlockEntityRenderers.register(ModBlockEntities.TELEPORT_ANCHOR, TeleportAnchorBlockEntityRenderer::new);
        DebugLogger.CLIENT.debug("Client", "注册复制方块方块实体渲染器...");
        BlockEntityRenderers.register(ModBlockEntities.DUPLICATE_BLOCK, DuplicateBlockEntityRenderer::new);
        // 大字牌：牌板走普通方块模型，渲染器只负责牌面上那一个大字
        DebugLogger.CLIENT.debug("Client", "注册大字牌方块实体渲染器...");
        BlockEntityRenderers.register(ModBlockEntities.LARGE_SIGN, LargeSignBlockEntityRenderer::new);

        StartupLoadingStatus.beginStage("生物渲染器");
        // 猫渲染器：用 GeckoLib 模型整体接管原版 CatRenderer（正常态 idle/sit/running，对峙态 ha_qi）。
        // EntityRendererRegistry 虽被标记 @Deprecated（官方建议改用 EntityRenderers.register），
        // 但 26.2 的 EntityRenderers.register 是 private 且未被 Fabric TAW 放开，故仍用此入口。
        DebugLogger.CLIENT.debug("Client", "注册猫 GeckoLib 渲染器（老吴对峙）...");
        EntityRendererRegistry.register(EntityTypes.CAT, LaowuCatRenderer::new);
        DebugLogger.CLIENT.debug("Client", "注册变GAY法杖和 67 法杖文字弹渲染器...");
        EntityRendererRegistry.register(ModStaffEntities.GAY_STAFF_PROJECTILE,
                context -> new TextStaffProjectileRenderer(context, "gay_staff", 0.66F));
        EntityRendererRegistry.register(ModStaffEntities.SIX_SEVEN_STAFF_PROJECTILE,
                context -> new TextStaffProjectileRenderer(context, "67_staff", 0.46F));
        YouzaiMobRenderer.initialize();

        StartupLoadingStatus.beginStage("物品模型定义自检");
        // 物品模型定义自检：资源重载后校验模组物品是否都有 assets/youzaiworldcore/items/*.json
        // （缺失会导致该物品在物品栏/手持时渲染为黑紫丢失材质）
        DebugLogger.CLIENT.debug("Client", "注册物品模型定义自检...");
        ItemModelDefinitionValidator.register();

        StartupLoadingStatus.beginStage("菜单屏幕");
        DebugLogger.CLIENT.debug("Client", "注册菜单屏幕...");
        MenuScreens.register(ModMenuTypes.DECOMPOSITION_TABLE, DecompositionTableScreen::new);
        MenuScreens.register(ModMenuTypes.FLY_BEACON, FlyBeaconScreen::new);

        StartupLoadingStatus.beginStage("客户端网络");
        DebugLogger.CLIENT.debug("Client", "初始化客户端网络...");
        top.csituka.youzaiworldcore.network.ClientNetworking.initialize();
        top.csituka.youzaiworldcore.client.netmusic.NetMusicClient.initialize();
        top.csituka.youzaiworldcore.client.afk.AfkClientState.initialize();
        top.csituka.youzaiworldcore.client.title.TitleClientState.initialize();
        DebugLogger.CLIENT.debug("Client", "初始化 Mojang UUID 登录认证响应器...");
        top.csituka.youzaiworldcore.client.account.OnlineUuidLoginClient.initialize();

        StartupLoadingStatus.beginStage("客户端外部设置");
        DebugLogger.CLIENT.debug("Client", "加载客户端外部设置...");
        StartupLoadingStatus.beginStage("YZHUD 设置");
        DebugLogger.CLIENT.debug("Client", "加载 YZHUD 设置...");
        top.csituka.youzaiworldcore.client.config.YzHudSettings.load();
        top.csituka.youzaiworldcore.client.map.MapClient.initialize();
        top.csituka.youzaiworldcore.client.realm.CloudGateWindows.initialize();
        StartupLoadingStatus.beginStage("创造物品分组设置");
        top.csituka.youzaiworldcore.client.config.InventoryItemGroupsConfig.load();
        StartupLoadingStatus.beginStage("聊天配色设置");
        top.csituka.youzaiworldcore.client.config.ChatStyleSettings.load();
        top.csituka.youzaiworldcore.client.chat.ChatHudState.initialize();
        StartupLoadingStatus.beginStage("动态光源");
        top.csituka.youzaiworldcore.client.dynamiclight.DynamicLights.initialize();
        StartupLoadingStatus.beginStage("YZUI 侧边栏");
        DebugLogger.CLIENT.debug("Client", "初始化 YZUI 记分板侧边栏渲染...");
        ScoreboardSidebarRenderer.initialize();

        StartupLoadingStatus.beginStage("外观管理器");
        DebugLogger.CLIENT.debug("Client", "初始化自定义皮肤与披风客户端管理器...");
        CosmeticClientManager.initialize();

        StartupLoadingStatus.beginStage("更新检查器配置");
        // 加载更新检查器配置（客户端独立直连更新 API，用于标题界面公告）
        DebugLogger.CLIENT.debug("Client", "加载更新检查器配置...");
        ClientUpdateCheckerConfig.load();

        // 客户端启动时异步检查更新（与服务端解耦，标题界面尚未连服，无法依赖 S2C 推送；
        // 检查地址固定为可选 / 强制两个 API 端点，见 UpdateChecker）
        boolean checkUpdateOnStartup = ClientUpdateCheckerConfig.isEnabled()
                && ClientUpdateCheckerConfig.isCheckOnStartup();
        StartupLoadingStatus.beginStage(checkUpdateOnStartup ? "检查更新中" : "已跳过更新检查");
        if (checkUpdateOnStartup) {
            DebugLogger.CLIENT.debug("Client", "启动时异步检查更新...");
            UpdateChecker.checkAsync(DebugLogger.CLIENT).thenAccept(result -> {
                if (result != null) {
                    ClientUpdateState.set(result);
                    DebugLogger.CLIENT.debug("Client", "更新检查完成: updateAvailable={}, latest={}, forced={}, error={}", result.updateAvailable(), result.latestVersion(), result.forcedUpdate(), result.errorMessage());
                }
            });
        }

        StartupLoadingStatus.beginStage("语言补丁");
        LangPatchImpl.init();

        StartupLoadingStatus.beginStage("视觉增强");
        DebugLogger.CLIENT.debug("Client", "初始化高亮物品功能...");
        HighlightItemClient.initialize();

        DebugLogger.CLIENT.debug("Client", "初始化物品边框功能...");
        ItemBorderClient.initialize();

        DebugLogger.CLIENT.debug("Client", "初始化铁砧使用次数显示功能...");
        AnvilUsesClient.initialize();

        StartupLoadingStatus.beginStage("客户端命令");
        // 双开门功能客户端命令（解析后转发至服务端数据包）
        DebugLogger.CLIENT.debug("Client", "注册双开门客户端命令...");
        DoubleDoorsClientCommand.register();

        // 隐身功能客户端命令（解析后转发至服务端数据包）
        DebugLogger.CLIENT.debug("Client", "注册隐身客户端命令...");
        InvisibilityClientCommand.register();

        // 宠物管理命令转发客户端命令（解析后转发至服务端数据包）
        DebugLogger.CLIENT.debug("Client", "注册宠物管理命令客户端命令...");
        PetClientCommand.register();

        // 邮件系统客户端命令（解析后转发至服务端数据包）
        DebugLogger.CLIENT.debug("Client", "注册邮件系统客户端命令...");
        top.csituka.youzaiworldcore.command.MailClientCommand.register();

        // 聊天配色仅在本机生效，切换后立即重绘聊天记录
        top.csituka.youzaiworldcore.command.ChatStyleClientCommand.register();
        top.csituka.youzaiworldcore.command.DynamicLightsClientCommand.register();

        // 服务端 /yzwc 子命令客户端占位镜像：防止服务端专属子命令
        // （event / update / teleport_world / status 等）在客户端解析阶段被
        // Fabric 客户端命令机制拦截（报"错误的命令参数 at position 5"）
        DebugLogger.CLIENT.debug("Client", "注册服务端 /yzwc 子命令占位镜像...");
        top.csituka.youzaiworldcore.command.YzwcServerMirrorCommand.register();

        StartupLoadingStatus.beginStage("音频系统");
        DebugLogger.CLIENT.debug("Client", "初始化老吴贴贴音频系统...");
        top.csituka.youzaiworldcore.client.laowumeme.LaowuModSounds.init();
        top.csituka.youzaiworldcore.client.laowumeme.LaowuAudioPool.init();

        StartupLoadingStatus.beginStage("工具信息 HUD");
        DebugLogger.CLIENT.debug("Client", "注册工具信息 HUD 叠加层...");
        ToolInfoOverlay.register();

        StartupLoadingStatus.beginStage("YZUI × Jade 样式桥接");
        DebugLogger.CLIENT.debug("Client", "初始化 YZUI × Jade 样式桥接（Jade 主题注入）...");
        top.csituka.youzaiworldcore.client.jade.YzuiJadeStyleManager.initialize();

        StartupLoadingStatus.beginStage("方块动画粒子");
        DebugLogger.CLIENT.debug("Client", "注册方块动画粒子渲染器...");
        BlockAnimationRenderer.register();

        StartupLoadingStatus.beginStage("物品闪烁粒子");
        DebugLogger.CLIENT.debug("Client", "注册物品闪烁粒子渲染器...");
        ItemSparkleRenderer.register();

        StartupLoadingStatus.beginStage("Meme 画作交互");
        // meme_12（派蒙画）右键点击打开外部链接
        DebugLogger.CLIENT.debug("Client", "注册 MemePaintingClickHandler...");
        MemePaintingClickHandler.register();

        StartupLoadingStatus.beginStage("完成客户端扩展");
        DebugLogger.CLIENT.notice("Client", "客户端初始化完成 (devMode={}, logLevel={})", DebugLogger.CLIENT.isDevModeEnabled(), DebugLogger.CLIENT.getLogLevel());
        StartupLoadingStatus.completeStage();

        DebugLogger.CLIENT.exiting("Client", "onInitializeClient");
    }

    private void onClientTick(Minecraft client) {
        // YZUI × Jade 样式桥接：维持/切换 Jade 活动主题（需在任何早退判断之前，
        // 保证无论是否打开界面、开关状态都持续同步；Jade 未安装时零开销短路）
        top.csituka.youzaiworldcore.client.jade.YzuiJadeStyleManager.onClientTick();

        // AFK 心跳：需在 GUI 打开早退之前发送（任何界面状态下都要维持心跳）
        top.csituka.youzaiworldcore.client.afk.AfkInputTracker.onClientTick(client);

        // 消费拾取通知队列（从 Netty 线程捕获的数据在主线程上创建条目）
        AddEntriesHandler.drainQueue();

        DrawEntriesHandler.INSTANCE.tick();

        // 更新传送 FOV 动画（在游戏内且不论是否在 GUI 中都持续更新）
        TeleportFovEffect.tick();

        // 老吴贴贴：生成愤怒粒子（active 配对中点持续冒出，直到状态结束；内部判空）
        top.csituka.youzaiworldcore.client.laowumeme.LaowuMemeClientState.get().tick();

        // 高亮物品功能：键位处理（即使界面打开也需响应，故置于界面早退判断之前）
        HighlightItemClient.onClientTick(client);

        if (!windowIconSet) {
            long handle = client.getWindow().handle();
            if (handle != 0) {
                setWindowIcon(handle);
                windowIconSet = true;
            }
        }

        // 首次启动导览必须复用已经存在的标题屏幕实例，关闭后返回原屏幕，
        // 避免重新创建 TitleScreen 导致全景旋转进度重置。
        if (!top.csituka.youzaiworldcore.client.config.ClientExternalSettings.isWelcomeGuideCompleted()
                && client.player == null
                && client.gui.screen() instanceof TitleScreen titleScreen) {
            DebugLogger.CLIENT.debug("Client", "首次启动欢迎导览尚未完成，打开导览界面");
            client.gui.setScreen(new WelcomeGuideScreen(titleScreen));
            return;
        }

        if (client.player == null || client.gui.screen() != null) {
            return;
        }

        boolean isShiftPressed = InputConstants.isKeyDown(InputConstants.KEY_LSHIFT)
                || InputConstants.isKeyDown(InputConstants.KEY_RSHIFT);
        boolean isFPressed = InputConstants.isKeyDown(InputConstants.KEY_F);
        boolean isPressed = isShiftPressed && isFPressed;

        DebugLogger.CLIENT.branch("Client", "检测 Shift+F 快捷键", isPressed);
        if (isPressed && !wasPressed) {
            DebugLogger.CLIENT.debug("Client", "Shift+F 触发，打开主菜单");
            client.setScreenAndShow(new MenuScreen(new MainMenuElements()));
        }

        wasPressed = isPressed;
    }

    /**
     * 使用模组资源中的 jar_icon.png 设置 Minecraft 窗口图标（任务栏和标题栏）。
     */
    private static void setWindowIcon(long windowHandle) {
        try (var stream = Minecraft.class.getClassLoader()
                .getResourceAsStream("assets/youzaiworldcore/jar_icon.png")) {

            if (stream == null) {
                DebugLogger.CLIENT.warn("Client", "窗口图标资源 jar_icon.png 未找到");
                return;
            }

            // 使用纯 Java ImageIO 解码 PNG（避免 STBImage 的 native 崩溃问题）
            BufferedImage image = ImageIO.read(stream);
            int width = image.getWidth();
            int height = image.getHeight();

            // BufferedImage.getRGB 返回 ARGB（高位 A，次高 R，次次高 G，低位 B）
            // SDL 的 ABGR8888 在小端内存中按 R、G、B、A 排列，与原版窗口图标使用的格式相同
            ByteBuffer buffer = MemoryUtil.memAlloc(width * height * 4);
            try {
                for (int y = 0; y < height; y++) {
                    for (int x = 0; x < width; x++) {
                        int argb = image.getRGB(x, y);
                        buffer.put((byte) ((argb >> 16) & 0xFF)); // R
                        buffer.put((byte) ((argb >> 8) & 0xFF)); // G
                        buffer.put((byte) (argb & 0xFF)); // B
                        buffer.put((byte) ((argb >> 24) & 0xFF)); // A
                    }
                }
                buffer.flip();

                SDL_Surface surface = SDLSurface.SDL_CreateSurfaceFrom(width, height,
                        SDLPixels.SDL_PIXELFORMAT_ABGR8888, buffer, width * 4);
                if (surface == null) {
                    DebugLogger.CLIENT.warn("Client", "无法创建窗口图标 Surface");
                    return;
                }
                try {
                    if (SDLVideo.SDL_SetWindowIcon(windowHandle, surface)) {
                        DebugLogger.CLIENT.debug("Client", "窗口图标已设置为 jar_icon.png ({}x{})", width, height);
                    } else {
                        DebugLogger.CLIENT.warn("Client", "设置窗口图标失败");
                    }
                } finally {
                    SDLSurface.SDL_DestroySurface(surface);
                }
            } finally {
                MemoryUtil.memFree(buffer);
            }
        } catch (Exception e) {
            DebugLogger.CLIENT.error("Client", "设置窗口图标时出错", e);
        }
    }
}
