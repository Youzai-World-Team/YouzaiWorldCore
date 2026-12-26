# AGENTS.md — YouzaiWorldCore AI 开发助手上下文

> 本文件为 AI 开发助手（Claude Code / Copilot / Cursor 等）提供快速理解本项目所需的集中上下文。
> 面向人类的完整功能说明见 [README.md](./README.md)（中文）与 [README.EN.md](./README.EN.md)（英文）；界面草稿见 [DESIGN.md](./DESIGN.md)。

---

## 1. 项目概述

| 项目 | 说明 |
|------|------|
| 名称 | **YouzaiWorldCore（悠哉世界核心模组）** |
| 模组 ID | `youzaiworldcore` |
| 类型 | Minecraft **Fabric** 模组（服务端玩法核心 + 配套客户端 UI） |
| 目标 | 为「悠哉世界」多人服务器提供统一的玩法、账户、UI、管理能力，取代大量零散插件 |
| 仓库 | https://github.com/Youzai-World-Team/YouzaiWorldCore |
| 官网 | https://mcyzw.top |
| 许可证 | Apache-2.0 |

**主要功能域**（40+ 个功能模块，详见 README 的「功能介绍」章节）：

- **账户与安全**：离线服注册/登录/改密/注销、每次加入重新认证、登录冷却与锁定
- **UI 系统**：YZUI 界面重绘（物品栏 / HUD / 配方书）、GUI 主菜单、标题界面与窗口定制
- **客户端动态光源**：默认关闭，视觉设置页和 `/yzwc function dynamic_lights [true|false]` 可切换；配置为 `dynamic_lights_module.enabled`。从原版同步的实体位置、双手／头部装备、掉落物及燃烧状态采集光源，开启方能看到附近玩家照亮的区域，无额外数据包、不改变服务端光照。`client/dynamiclight` 的不可变分节索引由 `RenderSectionRegionMixin` 绑定到每次编译；`LightCoordsUtilMixin` 与 `EntityRendererDynamicLightMixin` 仅修饰渲染返回值。离线验证 `PYTHONDONTWRITEBYTECODE=1 python3 tools/verify_dynamic_lights.py`，边界与联机验收见 `docs/DYNAMIC_LIGHTS.md`
- **聊天消息**：聊天 / 私信 / 游戏 / 模组 / 成就 / 加入 / 死亡 / 退出八类固定排版，冒险等级与佩戴称号由服务端生成，未佩戴时保留等级后的 `·`。服务端玩家名带基础渐变，客户端只为显示副本的前缀着色并合并连续重复，正文原色、交互与签名保留。`ChatPlayerInfo` 为玩家名附加发送时的等级、升级经验、称号和游戏模式悬停卡，覆盖普通聊天、私信、事件、玩家游戏消息和私信回执收件人；默认渐变，`/yzwc chat_style plain|gradient` 切换并即时重绘历史，本机设置位于 `chat_style_module.style`。四类事件标签使用金、绿、红、灰蓝配色，`PlayerAdvancementsChatMixin` 只替换原版成就广播文本，成就名称保留原色和悬停；加入、退出和死亡仍支持自定义正文模板，`chat_format_module.enabled` 控制四类事件样式。`ClientCommandSuggestionsMixin` 修复 Fabric 合并同名 `/yzwc` 根后丢失补全子节点的问题。聊天类型 `youzaiworldcore:chat_line`，旧聊天及私信模板不再读取，详见 `docs/CHAT_MESSAGES.md`；离线验证 `python3 tools/verify_chat_messages.py` 与 `python3 tools/verify_chat_runtime.py`
- **玩法系统**：魔力、冒险等级与属性加点、传送锚点与传送卷轴、玩家传送请求（/tpa）、维度池、宠物、邮件、统计、AFK 挂机检测、隐身、坐姿、双开门、试炼宝库无限领奖
- **游玩指引手册**：`guidebook` 提供数据包 DAG、提前条件、奖励防重、管理撤销与世界持久化；`client/guidebook` 复用 YZUI、JEI 与 YZHUD，使用可修改的原版进度按键（默认 L）。内置 29 条路线 / 394 个节点；数据格式、指令和隔离验证见 `docs/GUIDE_BOOK.md`，模组版本见 `docs/GUIDE_BOOK_COVERAGE.json`。验证入口为 `tools/verify_guide_book{,_runtime,_server,_sources}.py`，不执行整包 Gradle 构建。
- **内容扩展**：悠哉系列矿物/工具/法杖、自定义方块与方块实体（含魔力台）、自定义附魔（12 个）、音乐唱片、Meme 画作、成就、村庄结构注入、云原神遗迹结构、老吴贴贴彩蛋、Technoblade 纪念皇冠
- **运营支撑**：LuckPerms 权限集成、Placeholder API 占位符、更新检查、配置导入导出、调试日志体系

**目标用户**：服务器运维/管理员（配置与指令）、服务器玩家（客户端 UI 与玩法）、参与开发的模组开发者。

---

聊天界面补充：`YzuiChatLayout` / `YzuiChatRenderer` 与 `ChatHudController` 提供可移动、独立调节宽高的聊天 HUD，五类标签、搜索、复制、时间戳、未读、屏蔽与 @ 提醒；玩家可选常驻或淡出。`ChatHudHistory` 仅保留本次连接的 2000 条原始消息，显示筛选不删除历史。`ChatArchive` 经服务端 HMAC 与持久化 SQLite outbox 同步至 API 后台；私信、定向和本机通知需独立权限。`CommandBranchHelp` 按真实 Brigadier 字面量路径匹配 236 项用途说明，原生 tooltip 优先。独立回归 `python3 -B tools/verify_yzui_chat.py --java-home <JDK25目录>` 使用真实依赖隔离编译和 Mixin 变换；说明与游戏验收见 `docs/YZUI_CHAT.md`。

动态维度管理补充：`dimension/` 负责 `/yzwc md`、世界侧配置、原版 ServerLevel 生命周期和异步单维度导入；`mixin/dimension` 提供独立种子、传送门路由与原版内联维度类型同步。客户端 `client/dimension/DimensionNames` 同步在线维度列表和显示名称。绑定不改变维度池归属，不实现末影龙战斗；配置随全局备份，区块和实体不备份。完整说明见 `docs/DIMENSION_MANAGEMENT.md`。隔离验证 `python3 -B tools/verify_dimension_management.py`，不运行整包 Gradle 构建。

运行日志修复补充：`BaseFireDimensionMixin` 按实际下界绑定开放原版点火；维度指令翻译使用 `Component.translatableEscape`，禁止直接发送含 `Identifier` 的翻译参数。API 关闭时统计和邮件后台任务暂停请求，月度统计批次保留并按至少 1200 tick 的间隔自动重试；珍珠预设遵循默认堆叠上限，高亮预设颜色参数只接受枚举名称。真实点火、聊天包、统计批次和珍珠预设检查纳入动态维度验收，高亮命令检查纳入 `tools/verify_command_routing.py`，说明见 `docs/RUNTIME_LOG_FIXES.md`。

暮色森林补充：`/yzwc md set <child> as_twilight_forest <parent>` 使用第三种单层绑定，不改变维度池；父侧 `twilight_forest` 与子侧 `TWILIGHT_FOREST` 持久化。`mixin/dimension/Twilight*` 通过可选字符串目标、`@Pseudo` 和静态 Invoker 接入暮色原生玩家激活、门的目的地及备用建门比例；核心源码不依赖暮色类。未安装时拒绝新增关系，未绑定的受管理维度禁止激活及传送。实际 JAR 验证 `python3 -B tools/verify_twilight_portals.py`，说明见 `docs/TWILIGHT_PORTALS.md`；原有维度回归仍运行 `tools/verify_dimension_management.py`。

聊天保护补充：`chat/privacy`、`mixin/chat/privacy` 与客户端 `mixin/client/chat/privacy` 在两端默认强制剔除普通聊天和聊天命令签名，忽略聊天公钥会话，保留玩家聊天包、原版过滤、频道、私信范围与归档 ID。两端 `chat_privacy_module` 默认要求对端兼容保护协议；`ChatPrivacyPayload` 使用版本和本次连接令牌握手，不代替账户认证。客户端统一隐藏聊天举报按钮和安全聊天过滤，并可隐藏验证标记及 Toast；独立 `telemetry_module` 默认禁用 Mojang 遥测和原版/YZUI 入口。服务端 `/yzwc reload` 重读并重新握手，总开关改变时要求重连。验证 `python3 -B tools/verify_chat_privacy.py` 包含真实数据包、17 个 Mixin、参数复制、握手事件边界和原有 HUD/归档回归；原有聊天与类型检查仍保留，不运行整包 Gradle。详见 `docs/CHAT_PRIVACY.md`。

## 2. 技术栈

| 依赖 | 版本 | 来源 / 用途 |
|------|------|------------|
| Minecraft | **26.3** | `gradle.properties: minecraft_version` |
| Java | **25**（`targetJavaVersion = 25`，Mixin `compatibilityLevel: JAVA_25`） | 编译与运行均需 JDK 25+ |
| Gradle | **9.9.4**（wrapper） | `gradle/wrapper/gradle-wrapper.properties` |
| Fabric Loom | **1.19.7** | 构建插件，启用 `splitEnvironmentSourceSets()` |
| Fabric Loader | 0.20.1 | — |
| Fabric API | 0.169.0+26.3 | 事件 / 网络 / 命令 / 生物群系修改 |
| Placeholder API (eu.pb4) | 3.2.0+26.3 | 文本占位符（硬依赖） |
| Trinkets (eu.pb4) | 4.2.1+26.3（模组 ID `trinkets_updated`） | 饰品槽（硬依赖） |
| GeckoLib | 5.5.7+ | 实体动画与模型渲染（硬依赖，老吴贴贴 Geo 模型等） |
| Moog's Structure Lib | 4.1.0-fabric-26.3（Modrinth Maven） | 结构注入相关（硬依赖） |
| ModMenu | 21.0.2 | `compileOnly`，配置入口（硬依赖声明） |
| Fabric Permissions API | 0.7.2 | `include(implementation(...))`，已内置打包 |
| JEI / MezzConfig | 31.25.0.136 / 0.7.1 | 两端必装，JEI 游戏内 YZUI 适配 |
| MezzConfig GUI | mc26.3-0.6.6 | 开发客户端依赖，发行可选 |
| LuckPerms API | 5.5 | `compileOnly`，运行时可选，缺失时回退原版 OP 等级 |
| Gson | 随 MC 提供 | 非地图模块 JSON 配置持久化 |
| SQLite JDBC | 3.54.1.0（内置打包） | YZMAP 配置与数据持久化 |
| SLF4J | 随 MC 提供 | 日志底座（经 `DebugLogger` 包装） |

模组版本：`mod_version = 5.15.10-indev`，`maven_group = top.csituka`，`archives_base_name = YouzaiWorldCore`。

**`fabric.mod.json` 依赖声明**：`depends` 包含加载器/Java/Minecraft，以及 `fabric-api`、`placeholder-api`、`modmenu`、`moogs_structures`、`trinkets_updated`、`geckolib`、`jei`、`mezz_config`。JEI 与 MezzConfig 按用户要求为两端必装，最低版本分别为 31.25.0.136 / 0.7.1；MezzConfig GUI 为可选客户端配置入口。所有版本范围从 `gradle.properties` 展开；手册内容模组、对应主体与职业工作方块资料共 31 项列在 `recommends`，其他可选模组见 `suggests`。本地 `run/mods` 已配置 55 个 26.3 模组及前置，版本清单和 VS Code 修复见 `docs/DEV_ENVIRONMENT_26_3.md`。

**Maven 仓库**：mavenCentral、mavenLocal、`maven.nucleoid.xyz`（eu.pb4）、`maven.lucko.me`（LuckPerms）、`maven.terraformersmc.com`（ModMenu）、`api.modrinth.com/maven`（Moog's Structure Lib）；JEI/Mezz 使用 `maven.blamejared.com`；插件仓库额外含 `maven.fabricmc.net` 与 SpongePowered。

`me.lucko`（Fabric Permissions API）通过 `exclusiveContent` 专用 Google Maven Central 镜像解析，以绕过当前网络的 Central HTTP 403。版本和坐标保持不变；不再需要临时 init script，VS Code Gradle 导入直接使用仓库配置。

---

## 3. 项目结构

本项目使用 **Loom 分环境源集**（`splitEnvironmentSourceSets`），生产代码使用 `main` 和 `client` 源集。维度池的服务端验证入口在 `src/test/java`，由 `tools/verify_dimension_pools.py` 在隔离的 Fabric 服务端执行。

```
YouzaiWorldCore/
├── build.gradle / settings.gradle / gradle.properties   # 构建脚本与版本变量（改版本号只改 gradle.properties）
├── gradlew / gradlew.bat / gradle/wrapper/              # Gradle Wrapper 9.9.4
├── .github/workflows/build.yml                          # CI：JDK 25 + ./gradlew jar，上传 build/libs
├── README.md / README.EN.md                             # 面向用户的完整功能文档（含指令树、权限表、数据包表）
├── DESIGN.md                                            # 菜单草稿设计 + 固定的 AI 提示词
├── 邮件系统规划.md                                       # 邮件系统详细设计文档
├── AGENTS.md                                            # 本文件
├── minecraft_jar/{26.1.1,26.2,26.3}/                    # ⚠️ 反编译参考用的原版 jar（已 gitignore）
├── json/                                                # 更新检查器远程 JSON 样例（版本/公告）
├── Resources/                                           # 设计源文件（.psd）与截图
├── run/                                                 # 开发运行目录（已 gitignore），运行期文件落在 run/yzwc/server/ 与 run/<world>/data/yzwc/
├── config/ · bin/ · build/ · .gradle/                    # 生成物 / IDE 输出（勿手工编辑）
│
├── src/main/java/top/csituka/youzaiworldcore/           # 通用 + 服务端（权威逻辑）
│   ├── YouzaiworldCore.java          # ModInitializer 主入口：所有子系统在此按序 initialize()/register()
│   ├── account/                      # 账户认证（command / data / mixin / util 子包）
│   ├── afk/                          # AFK 挂机检测
│   ├── api/                          # ⭐ Api 网桥（ApiHttp 统一 HMAC 签名与传输 + ApiServiceClient 账户/会话/外观）
│   ├── block/ + block/entity/        # 自定义方块与方块实体（分解台 / 飞行信标 / 传送锚点 / 魔力台）
│   ├── command/                      # 服务端命令（Afk / Event / Function / Reload / TeleportAnchor / Update）
│   ├── component/                    # 自定义数据组件（ModDataComponents）
│   ├── config/                       # ⭐ 统一存放层（ModPaths / GlobalSettings / UserSettings / JsonFileStore / ConfigSection / ConfigCrash / TempManager）+ 各模块配置类
│   ├── damagenumber/                 # 伤害跳字服务端广播（DamageNumberHandler）
│   ├── data/                         # SavedData 持久化（传送锚点）
│   ├── dimensionalinventories/       # 维度池（跨维度独立背包）
│   ├── enchantment/ · enchlevellangpatch/  # 自定义附魔 / 附魔等级语言补丁（api + impl）
│   ├── entity/seat/                  # 座椅实体
│   ├── event/                        # 31 个事件处理器（末地门 / 双开门 / 老吴贴贴 / 虚空杖 / 骨粉甘蔗 / 带电苦力怕 / 监守者 / 切石机 / 传送卷轴蓄力 / 生命汲取 / 风弹 / 熔炼 / 阳光修复 / 乐魂涡轮 / 幼年僵尸 / 唱片机循环 / 合成音效 / Meme画作掉落 / 铁锭修铁砧 / 死亡音效 …）
│   ├── invisibility/ · mana/ · respawn/ · skill/ · status/ · trialvault/   # 各玩法子系统
│   ├── item/{,preset,tool}/          # 物品、预设物品、悠哉工具、创造标签页（7 个）
│   ├── luckperms/LuckPermsHelper.java# 统一鉴权入口（权限节点常量 + OP 回退）
│   ├── mail/                         # 邮件系统（Mail / MailManager / MailApiClient / MailSettings；数据在 Api 服务端）
│   ├── mixin/                        # 服务端 Mixin（35 个；子包：afk / babyzombie / chargedcreeper / craftsound / damagenumber / doubledoors / invisibility / jukebox / painting / pet / seat / skill / trialvault）
│   ├── network/                      # 72 个 Payload 记录类 + ModNetworking 统一注册 + MailStreamCodecs
│   ├── pet/{,command,config,event}/  # 宠物系统
│   ├── placeholders/                 # Placeholder API 占位符（32 个）
│   ├── screen/{,slot}/               # 容器菜单（AbstractContainerMenu）
│   ├── sound/                         # 自定义 SoundEvent（cloud_genshin）
│   ├── update/                       # 更新检查器
│   ├── util/BackupArchive.java       # 备份 zip 读写工具
│   ├── util/DebugLogger.java         # ⭐ 调试日志工具（新增功能必须使用）
│   └── worldgen/                     # 村庄传送锚点结构注入
│
├── src/main/resources/
│   ├── fabric.mod.json               # 模组元数据、entrypoints、mixins、depends（版本占位符由 processResources 展开）
│   ├── youzaiworldcore.mixins.json / youzaiworldcore.account.mixins.json
│   ├── assets/youzaiworldcore/       # 纹理、模型、blockstates、sounds（4 个 .ogg）、画作纹理（12 张）
│   ├── assets/youzaiworldcore/lang/  # ⭐ 10 种语言（zh_cn/zh_hk/zh_tw/lzh/en_us/en_gb/de_de/es_es/fr_fr/ru_ru），每个文件 738 行 / 736 键，新增语言键需 10 个文件全部补齐
│   ├── assets/minecraft/ · assets/advancementplaques/  # 原版与第三方资源覆盖（字体、标题、GUI）
│   └── data/                         # 成就（31 个）、配方（20 个）、战利品表（方块 6 + 箱子 4）、维度、结构（9 个：5 村庄变体 + 3 遗迹 + cloud_genshin_ruins）、模板池、tags、附魔（12 个 JSON）、jukebox_song、trinkets 槽位定义
│
├── src/client/java/top/csituka/youzaiworldcore/         # 仅客户端
│   ├── client/Client.java            # ClientModInitializer 入口
│   ├── client/DataGenerator.java     # fabric-datagen 入口
│   ├── client/ModMenuIntegration.java
│   ├── client/chat/                   # 聊天配色（ChatMessageRenderer / ChatStyleMode）与原始历史重复计数
│   ├── client/{config,hud,screen,renderer,render,pickup,effect,skill,update,video,resource,accessor,laowumeme,particle,higherchat,afk}/
│   ├── command/                      # 客户端命令（仅解析并转发数据包）
│   ├── highlightitem/ · itemborder/ · anviluses/        # 纯客户端增强
│   ├── laowumeme/                     # 老吴贴贴客户端（Geo 模型/渲染/音效池）
│   ├── mixin/client/                 # 60 个客户端 Mixin（已注册于 mixins.json；子包：afk / enchlevellangpatch / food / highlightitem / itemborder / laowumeme / seat / technocrown）
│   └── network/ClientNetworking.java
│
└── src/client/resources/
    ├── youzaiworldcore.client.mixins.json
    └── youzaiworldcore.client.accesswidener   # AccessWidener（仅客户端环境）
```

**入口点（`fabric.mod.json`）**

| 类型 | 类 |
|------|-----|
| `main` | `top.csituka.youzaiworldcore.YouzaiworldCore`、`...placeholders.LuckPermsFabricPlaceholders` |
| `client` | `top.csituka.youzaiworldcore.client.Client` |
| `fabric-datagen` | `top.csituka.youzaiworldcore.client.DataGenerator` |
| `modmenu` | `top.csituka.youzaiworldcore.client.ModMenuIntegration` |

---

## 4. 开发规范

### 4.1 Minecraft 26.3 映射（最重要）

- 26.1 之后 Mojang 采用**新命名规则且官方 jar 已去混淆**，可直接反编译 `minecraft_jar/26.3/26.3.jar` 查证实现。
- **实现新功能前务必先反编译核验签名**，不要凭旧版本（1.20.x / 1.21.x）记忆写代码，API 变动很大。
- 已知重命名示例（本项目全量遵循）：
  - `ResourceLocation` → **`net.minecraft.resources.Identifier`**（构造用 `Identifier.fromNamespaceAndPath(MOD_ID, path)`），项目中 `ResourceLocation` 出现次数为 **0**。
  - `RenderType` 迁至 `net.minecraft.client.renderer.rendertype` 包（见 accesswidener）。
  - 权限检查相关：`net.minecraft.server.permissions.PermissionCheck`。
- 26.2 → 26.3 迁移要点（已全部完成，新代码请沿用）：
  - 窗口与输入改用 **SDL3**（不再有 `org.lwjgl.glfw`）：`KeyEvent.key()` 是 SDL 扫描码，鼠标左/中/右键为 1/2/3；一律使用 `InputConstants` 常量，不要写数字键码。容器点击协议仍是左 0 / 右 1 / 中 2，换算见 `ContainerMouseButtons`。
  - `RenderPipeline`、`ColorTargetState`、`GpuTexture` 等渲染类迁至 `com.mojang.renderpearl.api.*`；`PoseStack.mulPose(Quaternion)` 改为 `rotate`。
  - 方块不再声明 `codec()` / `simpleCodec`；`HoeItem` / `ShovelItem` 已移除，改用 `Item.Properties#hoe/shovel`；红石线连接改为覆写 `shouldRedstoneWireConnectTo`。
  - 数据包：战利品条件/函数的分派键 `condition` / `function` 统一为 `type`，列表字段 `conditions` / `functions` 改为 `condition` / `modifier`；进度的 `player` 是单个条件（可直接写谓词 ID），`recipe_unlocked` 用 `recipes`；`worldgen/configured_feature` 改为 `worldgen/feature` 且配置平铺；方块状态写作 ID 字符串或 `{"id", "properties"}`。
  - 模组自行保存的物品 NBT 不经过原版存档升级，读取时用 `util/ItemStackNbtUpgrader` 走 DataFixer。
- 反编译速查命令见 [§5.3](#53-反编译原版-jar)。

### 4.2 日志规范（强制）

所有新增日志必须经过 `DebugLogger.SERVER` / `DebugLogger.CLIENT` 或其绑定模块名的 `ModuleLogger`，禁止裸用 SLF4J / Log4j 或 `System.out`。日志基础设施本身除外。所有消息参数统一使用 `{}`，禁止在日志模板使用 `%s` / `%d` / `%.2f` 或预先调用 `String.format` / `.formatted()`；精度和补零使用惰性的 `LogValues` 参数。

```java
DebugLogger.SERVER.info("ModuleName", "已加载 {} 条记录", count);
DebugLogger.CLIENT.debug("ModuleName", "界面操作：{}", action);
DebugLogger.SERVER.branch("ModuleName", "player has permission", hasPerm);
DebugLogger.SERVER.stateChange("ModuleName", playerName, "level", old, now);
DebugLogger.SERVER.notice("ModuleName", "服务端初始化完成");
DebugLogger.SERVER.exception("ModuleName", "saveData", error);
if (DebugLogger.CLIENT.isEnabled(DebugLogger.LEVEL_DEBUG)) {
    DebugLogger.CLIENT.entering("ModuleName", "render", "param=" + expensiveDescription());
}
```

| 类别 | 值 | 输出内容 |
|------|----|---------|
| 普通日志 | 始终输出 | `notice` / `warn` / `error` / `exception` / `exceptionSummary`；启停、更新、账户审计、管理员操作和真实故障 |
| `LEVEL_OFF` | 0 | 关闭诊断日志，普通日志仍保留 |
| `LEVEL_BASIC` | 1 | `info` / `stateChange`；配置和数据摘要、重要状态与结果 |
| `LEVEL_DETAILED` | 2 | 追加 `debug` / `branch` / `debugStateChange`；注册、网络、UI 操作及计算细节 |
| `LEVEL_DEBUG` | 3 | 追加 `trace` / `entering` / `exiting` / `traceBranch` / `traceStateChange`；每帧、tick、逐物品或实体追踪 |

诊断日志要求对应端 `core_module.dev_mode_enabled: true` 且达到 `core_module.log_level`（0–3）。两端默认关闭开发者模式、级别0；服务端配置在 `yzwc/server/config/global_settings.json`，客户端在 `yzwc/client/global_settings.json`。`GlobalSettings.load()` / `ClientGlobalSettings.load()` 在读入文件后立即应用本端日志配置。客户端设置即时生效，服务端 `/yzwc reload` 即时生效；没有跨端镜像字段。

两端分别写入 `logs/youzaiworldcore-server.log` / `logs/youzaiworldcore-client.log`，20 MB或启动时轮转、各保留5份压缩归档。格式为 `[yyyy-MM-dd HH:mm:ss.SSS] [LEVEL] [CLIENT|SERVER] [Module] 描述`；入口 / 出口真正使用 TRACE，不改游戏根日志阈值。带参数或文本构建的高频调用必须先判本端 `isEnabled`，避免关闭日志时仍分配数组或拼接字符串。

共享文件工具用 `DebugLogger.forFile(path)` 按文件归属路由；通用资源注册才使用 `bootstrap()`；异步更新检查显式传入发起端实例。完整说明见 `docs/LOGGING.md`，逐文件档位见 `docs/LOGGING_AUDIT.md`。离线检查 `python3 tools/verify_logging.py --write-audit`，不执行整包 Gradle 构建。

### 4.3 文件存放规范（强制）

**YZMAP 例外（按用户要求）**：地图显示、布局、私人数据及客户端地形写入 `ModPaths.clientMapDatabase()`；服务端地图设置与玩家共享规则写入 `serverMapDatabase()`；世界地形与区块处理标记写入 `worldMapDatabase(server)`。全部使用 SQLite，不接入全局/个人 JSON 默认写入器，不迁移旧地图数据。游戏内共享地形采集自 Minecraft 区块文件；后台从 ElementsPanel 读取地图；详见 `docs/YZMAP.md`。

所有配置 / 数据 / 备份 / 缓存文件**只能**通过 `config/ModPaths` 取路径，禁止手写
`getConfigDir().resolve("youzaiworldcore")` 之类的散装路径。目录布局：

```
<gameDir>/yzwc/client/                       # 客户端配置（纯本机，不跨端同步）
├── global_settings.json                     # 客户端全部结构化配置，按功能模块分节
└── config/<模块名>/                         # 玩家直接提供的外部资源例外（如 cosmetic_module PNG）

<gameDir>/yzwc/server/                       # 服务端配置（与世界无关的内容）
├── config/
│   ├── global_settings.json                 # 全局配置，按功能模块分节
│   └── user_settings/<玩家UUID>.json        # 玩家个人配置，按功能模块分节
├── data/<模块名>/data.json                  # 各模块数据
├── backup/<模块名>/*.zip                    # 各模块备份（必须是 zip）
└── temp/<模块名>/                           # 各模块缓存（每次开服清空）

<world_name>/data/yzwc/                      # 需要随存档走的内容，同样的四层结构
└── config/ · data/<模块名>/ · backup/<模块名>/ · temp/<模块名>/
```

**客户端 vs 服务端**：

- **客户端配置**（`yzwc/client/global_settings.json`）：纯本机生效、不涉及服务端权威逻辑的设置
  （开发者模式、日志级别、YZUI 开关、物品高亮颜色、音频启用状态等）。
  客户端没有 data / backup / temp 子目录；需要玩家直接放置资源文件的模块可使用
  `yzwc/client/config/<模块名>/`，但结构化设置仍必须写入唯一的 `global_settings.json`。
  由 `ClientGlobalSettings.load()` 在 `Client.onInitializeClient()` 最开头加载。
- **服务端配置**（`yzwc/server/` 与 `<world_name>/data/yzwc/`）：涉及游戏逻辑、需要服务端权威保存的设置
  （账号系统、维度池、宠物数据、传送锚点坐标等）。由 `GlobalSettings.load()` 在服务端启动时加载。

**五条硬规则：**

1. **先分类再写配置**：所有 `.json` 配置文件的根节点是「模块名 → 该模块配置对象」，禁止在根节点直接写配置项。模块名统一登记在 `GlobalSettings` / `ClientGlobalSettings` 的常量里（`AFK_MODULE`、`PET_MODULE`、`CORE_MODULE` …），并与服务端的 `data/` `backup/` `temp/` 下的文件夹名保持一致。
2. **全局 vs 个人 vs 客户端**：
   - 与世界无关、对所有人生效的服务端配置写 `GlobalSettings.section(模块名)`；
   - 每位玩家各自一份的**且必须由服务端保存**的设置写 `UserSettings.section(uuid, 模块名)`；
   - 纯本机生效的客户端配置写 `ClientGlobalSettings.section(模块名)`。
   个人配置文件在 Api 确认账户注册时由 `AccountDataStorage` 创建、注销/删号成功后删除。
3. **读配置用强类型 getter**：`ConfigSection.getBoolean/getInt/getDouble/getString/getEnum/getStringList` 等。键缺失回落默认值；类型不符或越界一律走下面第 5 条的失败流程。本项目不做配置迁移，也不做静默降级。
4. **每个模块都要能生成自己的默认值**：模块配置类必须提供 `public static void writeDefaults()`（把字段**重置为 `DEFAULT_*` 常量**再 `save()`），并在 `DefaultSettingsWriter.writeAllDefaults()` / `ClientDefaultSettingsWriter.writeAllDefaults()` 里登记一行。新开服（文件不存在）时 `GlobalSettings.load()` / `ClientGlobalSettings.load()` 会直接写出一份含全部模块默认值的完整配置，而不是等各模块 `load()` 零散补齐。非全局的文件（玩家个人配置 / 各模块 `data.json`）通过 `JsonFileStore.setDefaultsWriter(...)` 注册自己的默认内容，再用 `loadOrCreateDefaults()` 读取。
5. **备份必须是 zip**：用 `util/BackupArchive` 写 `backup/<模块名>/xxx.zip`（压缩包内放同名 `.json`）。临时文件用 `TempManager.serverTempDir(模块名)` / `worldTempDir(server, 模块名)`，并且不得假设能跨重启存活。

**读到坏配置时的固定流程**（`JsonFileStore.fail` → `ConfigCrash`）：

1. 把出错文件改名隔离为 `<原文件名>.error`（已存在则追加 `-<时间戳>`，绝不覆盖已有隔离文件）；
2. 在原路径用该文件注册的默认内容**重新生成一份默认配置**；
3. 控制台打印「文件 / 位置 / 原因 / 隔离到哪 / 已重建哪个」；
4. 抛 `ConfigCrash.ConfigFormatException` 崩溃退出。

若第 1 步改名失败（文件被占用等），则**跳过第 2 步**，绝不覆盖管理员的现场。

新增模块时：
- **客户端模块**：在 `ClientGlobalSettings` 加一个模块名常量 → 写 `writeDefaults()` 并登记进 `ClientDefaultSettingsWriter` → 配置走 `ClientGlobalSettings.section(...)`。
- **服务端模块**：在 `GlobalSettings` 加一个模块名常量 → 写 `writeDefaults()` 并登记进 `DefaultSettingsWriter` → 配置走 `GlobalSettings.section(...)` / `UserSettings.section(...)` → 数据走 `ModPaths.serverData(模块名)` 或 `ModPaths.worldData(server, 模块名)`。

### 4.4 代码风格

- **缩进 4 空格**，UTF-8 编码（`options.encoding = "UTF-8"`），Java 25 语法（record / pattern matching / sealed 均可用）。
- **注释与用户可见文案一律中文**；类/公开方法写 Javadoc，说明用途、配置文件路径、权限节点。
- 大段逻辑用 `// ===== 分节标题 =====` 分隔（全项目统一风格）。
- 因 MC 源码缺少 `@Nullable` 标注，普遍在类上加 `@SuppressWarnings("null")`（必要时加 `"unused"`）以消除 IDE 噪音警告。
- 无状态工具类使用 `public final class` + 私有构造 + 静态方法；`DebugLogger` 使用独立的客户端 / 服务端实例。

### 4.5 命名约定

| 对象 | 约定 | 示例 |
|------|------|------|
| 包 | `top.csituka.youzaiworldcore.<功能域>` | `...youzaiworldcore.pet.command` |
| 注册聚合类 | `Mod<复数名>` + 静态 `initialize()` | `ModItems` / `ModBlocks` / `ModNetworking` / `ModMenuTypes` |
| 事件处理器 | `<功能>Handler` + 静态 `register()` | `DoubleDoorsHandler` |
| 配置类 | `<功能>Config` / `<功能>State` + `load()` / `save()` | `LaowuMemeConfig` |
| 网络包 | `<用途>Payload`（record，含 `ID`/`TYPE` 与 `STREAM_CODEC`） | `MailFetchPayload` |
| Mixin | `<目标类>Mixin` / `<目标类>Accessor` | `DoorBlockMixin`、`TargetGoalAccessor` |
| 客户端屏幕 | `<功能>Screen` | `MailComposeScreen` |
| 资源 ID | `snake_case` | `youzaiworldcore:teleport_anchor` |
| 语言键 | `<类别>.youzaiworldcore.<id>[.<后缀>]` | `item.youzaiworldcore.flame_staff.tooltip` |
| 权限节点 | `youzaiworldcore.command.<命令>[.<动作>]` | `youzaiworldcore.command.teleport_world` |
| Mixin 私有成员 | `youzaiworldcore$` 前缀 | `youzaiworldcore$logUpdate` |

### 4.6 提交与分支

- **主分支 `main`**，直接在 `main` 上开发并推送；PR 亦合入 `main`（CI 对 push 与 pull_request 均触发）。
- **提交信息为中文**，惯用形式（无强制 Conventional Commits）：
  - `功能：优化 YzuCreativeInventoryScreen 的拖拽逻辑，添加物品预览`
  - `为老吴贴贴功能添加愤怒粒子效果，优化猫模型动画参数`
  - `修复命令树` / `fix`（小修）
  - 极不稳定的中间态会显式标注，如 `(极度不稳定)fix`
- 一次提交聚焦一个功能点，正文说明"改了什么 + 为什么"。

---

## 5. 常用命令

> 仓库自带 Gradle Wrapper；Windows 下用 Git Bash 执行 `./gradlew`，PowerShell/CMD 用 `gradlew.bat`。
> **注意：项目约定由开发者本人执行构建，AI 助手默认不代为编译/构建。**

### 5.1 构建与运行

| 命令 | 说明 |
|------|------|
| `./gradlew build` | 全量构建（编译 + 打包 + sourcesJar） |
| `./gradlew jar` | 仅打包（CI 使用），产物在 `build/libs/` |
| `./gradlew runServer` | 启动开发服务端（**功能验证请用这个**） |
| `./gradlew runClient` | 启动开发客户端 |
| `./gradlew runDatagen` | 运行数据生成（`fabricApi.configureDataGeneration`） |
| `./gradlew genSources` | 生成带映射的 Minecraft 源码，供 IDE 跳转 |
| `./gradlew clean` | 清理 `build/` |
| `./gradlew --refresh-dependencies` | 依赖变更后刷新 |
| `./gradlew publishToMavenLocal` | 发布到本地 Maven（`maven-publish`） |

- 无格式化 / lint / 测试任务：**项目未配置 checkstyle、spotless，也没有测试源集**，`./gradlew test` 无意义。
- 离线 Java 警告检查：`python3 -B tools/verify_java_types.py --warnings --project-only --fail-on-warnings` 与 `python3 -B tools/verify_java_warnings.py`；后者使用 Eclipse 编译器验证空值、常规警告、诊断探针及序列化行为，不构建整包。依赖元数据警告仍单独报告，说明见 `docs/JAVA_WARNINGS.md`。
- 依赖"安装"即 Gradle 自动解析，无需额外命令。
- 本机 26.3 开发环境与 VS Code 配置见 `docs/DEV_ENVIRONMENT_26_3.md`。重新复制合金拓展 3.0.13 或森罗联动 1.0.7 的原版 JAR 后，应运行 `python3 -B tools/fix_dev_mod_recipes_26_3.py`：这些版本的三份联动配方仍使用旧格式，会阻止完整服务端载入。脚本只修正开发副本的 JSON，备份原始 JAR，支持重复执行；安装及修正哈希记录在 `run/mods/yzwc-26.3-manifest.json`。

### 5.2 Git

```bash
git status
git add -A && git commit -m "功能：<中文描述>"
git pull --rebase origin main
git push origin main
```

### 5.3 反编译原版 jar

原版 jar 位于 `minecraft_jar/26.3/26.3.jar`（另有 `26.2/`、`26.1.1/` 可对比差异）。该目录已 gitignore；**若不存在请直接询问开发者路径**。

```bash
# 列出 jar 内类
unzip -l minecraft_jar/26.3/26.3.jar | grep -i "ClassName"

# 解出目标类到临时目录后用 javap 查看签名 / 字节码
unzip -o -q minecraft_jar/26.3/26.3.jar "net/minecraft/<pkg>/<Class>.class" -d .tmp_decompile
"/c/Program Files/Java/25/bin/javap" -p .tmp_decompile/net/minecraft/<pkg>/<Class>.class      # 成员签名
"/c/Program Files/Java/25/bin/javap" -p -c .tmp_decompile/net/minecraft/<pkg>/<Class>.class   # 含字节码，可推断实现
```

同样的手法可用于 Fabric API / 第三方模组 jar（位于 `~/.gradle/caches/modules-2/files-2.1/`）。
`.tmp_decompile/` 是约定的临时解包目录，用完可清空。

---

## 6. 架构说明

### 6.1 环境划分（最关键的设计决策）

```
src/main  →  通用 + 服务端：权威状态、持久化、权限判定、命令逻辑
src/client →  仅客户端：渲染、GUI、HUD、输入、客户端命令（仅解析并转发）
```

- Loom 的 `splitEnvironmentSourceSets()` 保证客户端类不会被打进服务端 classpath；在 `src/main` 中**禁止**引用 `net.minecraft.client.*`。
- 客户端玩法命令（`/yzwc pet`、`/yzwc mail`、`/yzwc function *`）**只做参数解析并发包**，权威校验一律在服务端接收器中完成。`/yzwc chat_style` 等纯本机显示设置直接修改客户端配置，无需服务端权限或同步。

### 6.2 初始化时序

```
YouzaiworldCore.onInitialize()
 ├─ GlobalSettings.load()                  # 最先：读 yzwc/server/config/global_settings.json
 ├─ core_module 已在 GlobalSettings.load() 内应用到 DebugLogger.SERVER
 ├─ SERVER_STARTING: TempManager.clear...   # 每次开服清空 temp/
 ├─ LOGGER.info(LOGO)                      # ASCII 启动横幅
 ├─ ModDataComponents / ModBlocks / ModBlockEntities / ModItems
 ├─ ModSoundEvents / ModCreativeModeTabs / ModMenuTypes / ModNetworking / ModSeatEntities
 ├─ DamageNumberHandler.initialize()       # 伤害跳字
 ├─ 各 XxxHandler.register()               # 事件挂载（连锁采集/铁砧修复/坐姿/传送锚点/法杖/信标/切石机/龙翼/监守者/死亡音效/梯子/作物/头颅/三叉戟/紫颂/带电苦力怕/双开门/末地门/骨粉甘蔗/混凝土固化/附魔处理器/老吴贴贴/隐身…）
 ├─ 各 XxxConfig.load()                    # 子系统配置（事件开关/带电苦力怕/末地门/试炼宝库/老吴贴贴/更新检查/AFK/维度池/原地重生）
 ├─ 各子系统 Manager/Storage.initialize()   # 账户 / 冒险等级 / 属性 / 原地重生 / 宠物 / 统计 …（邮件只需 MailSettings.initialize()，数据在 Api）
 ├─ BiomeModifications.addFeature(...)     # 矿物生成
 ├─ ServerLifecycleEvents.SERVER_STARTING  # 村庄结构注入 + 应用待还原的玩家数据
 ├─ ServerLifecycleEvents.SERVER_STARTED   # 异步更新检查 + 邮件过期清理 + 启动每日备份调度
 ├─ ServerPlayConnectionEvents.JOIN        # AFK 登记 / 功能开关同步 / 邮件未读数推送（异步调 Api）
 ├─ ServerPlayConnectionEvents.DISCONNECT  # 隐身 / 维度池 / AFK / 外观收尾
 └─ CommandRegistrationCallback            # /yzwc 命令树注册
```

新增子系统时，按同样的模式在此处插入一行注册，并配对 `DebugLogger.info/entering/exiting`。

### 6.3 数据流

```
玩家操作
  ├─(A) 命令 /yzwc ...
  │      → Brigadier 解析
  │      → LuckPermsHelper.checkPermission(source, NODE, Commands.LEVEL_ADMINS)   # LP 优先，缺失回退 OP 等级
  │      → Manager 修改权威状态 → 持久化 → S2C 同步包
  │
  ├─(B) GUI / 按键
  │      → 客户端 Screen/命令构造 Payload → ServerPlayNetworking.send()
  │      → ModNetworking 中的 registerGlobalReceiver 校验并执行
  │      → 回发 S2C Payload → ClientNetworking 更新客户端缓存 → 界面重绘
  │
  └─(C) 世界交互（放置/破坏/攻击/右键）
         → Fabric 事件回调 或 Mixin 注入
         → Handler 处理 → 必要时同步客户端
```

### 6.4 关键设计决策

1. **配置全部为 JSON + Gson，且集中收拢**（详见 [§4.3](#43-文件存放规范强制)）。服务端本地配置包括全局 `yzwc/server/config/global_settings.json` 与玩家个人 `yzwc/server/config/user_settings/<UUID>.json`；游戏账户凭据、认证会话、登录冷却、皮肤/披风以及**邮件正文与每玩家收件箱**由 Api 服务端 SQLite 权威保存，模组不生成账户凭据 JSON，不保存外观 PNG，也不再保存邮件文件。数据 / 备份 / 缓存分别在 `yzwc/server/` 下的 `data/` `backup/` `temp/`，随存档走的同结构放在 `<world_name>/data/yzwc/`。各配置类仍是静态单例 `load()` / `save()`，但本地配置读写都走 `GlobalSettings` / `UserSettings`，分节缺失时自动写出默认值，格式非法则崩溃退出。客户端结构化配置集中在 `yzwc/client/global_settings.json`；玩家外部资源使用 `yzwc/client/config/<模块名>/`。
2. **网络层集中注册**：所有 Payload 的 `PayloadTypeRegistry` 注册与服务端接收器都写在 `ModNetworking.initialize()`，客户端接收器写在 `ClientNetworking`。Payload 一律用 `record` + `CustomPacketPayload.Type ID` + `StreamCodec STREAM_CODEC`。
3. **权限双轨制**：`LuckPermsHelper` 暴露权限节点常量与 `checkPermission(...)`；LuckPerms 未安装时**不抛异常**，自动回退到原版 OP 等级（`Commands.LEVEL_ADMINS` = 4）。新增命令请在此类中补充节点常量并同步更新 README 权限表。
4. **Mixin 三配置分离**：`youzaiworldcore.mixins.json`（服务端/通用）、`youzaiworldcore.account.mixins.json`（账户系统独立）、`youzaiworldcore.client.mixins.json`（客户端，`environment: client`）。新增 Mixin 必须登记进对应 JSON，否则不生效；`compatibilityLevel` 均为 `JAVA_25`，`injectors.defaultRequire = 1`，通用与客户端配置还开启了 `overwrites.requireAnnotations`。
5. **AccessWidener 仅客户端**：`src/client/resources/youzaiworldcore.client.accesswidener`，能用 Mixin `Accessor` 解决的优先用 Accessor，避免扩大可见性。
6. **单一命令根 `/yzwc`**：服务端子命令在 `YouzaiworldCore` 的 `CommandRegistrationCallback` 与 `command/` 包内注册；客户端子命令由 `src/client/.../command/` 下各类通过 `ClientCommandRegistrationCallback` 自行注册，并在 `Client.onInitializeClient()` 中调用其 `register()`。`ClientCommandSuggestionsMixin` 在 Fabric 执行前通过 `YzwcClientCommandRouting` 将没有客户端执行器的分支原样交给服务端，保留本机执行与参数错误；新增服务端分支无需同步占位镜像名单。真实执行器和 Mixin 回归运行 `python3 -B tools/verify_command_routing.py`，说明见 `docs/COMMAND_ROUTING.md`。
7. **移植功能原生重写**：参考其他模组（Double Doors、trial-chamber-time-removal、老吴贴贴等）的功能均为原生实现，不引入其依赖，注释中标注参考来源。
8. **Api 网桥单向且异步**：客户端**永远不直连 Api**（HMAC 密钥只在服务端的 `api_module.server_key` 里），链路固定为「客户端数据包 → Minecraft 服务端判权限 → `api/ApiHttp` 签名请求 → 回主线程推 S2C」。签名与传输只有 `ApiHttp` 一份实现，账户/外观走 `ApiServiceClient`，邮件走 `mail/MailApiClient`。所有 Api 调用**必须**用 `CompletableFuture.supplyAsync(...).whenComplete((r, e) -> server.execute(...))`，绝不能在主线程同步等 HTTP；回到主线程后先判 `player.hasDisconnected()` 再发包。需要 LuckPerms 或注册表（如邮件的接收范围解析、物品附件 NBT 序列化、奖励发放）的部分留在模组侧，Api 只负责存取。

---

## 7. 常见问题

### 环境要求
- **必须 JDK 25+**（`java -version` 确认）。低版本会在 `options.release = 25` 处直接失败。
- Windows 下 Gradle 需要足够内存：`gradle.properties` 中 `org.gradle.jvmargs=-Xmx1G`；大改动构建慢时可临时调高。
- 首次构建需联网下载 MC、映射与依赖，耗时较长；`genSources` 额外耗时数分钟。

### 运行与调试
- ⚠️ **测试必须在服务端进行**（`./gradlew runServer`）。单开客户端时账户、邮件、宠物、传送锚点等依赖服务端权威状态的功能都不会工作 —— 这是 `DESIGN.md` 首要提示。
- **诊断日志默认关闭**。排查时在对应端配置的 `core_module` 设置 `dev_mode_enabled: true`、`log_level: 1–3`，并查看对应端 `logs/youzaiworldcore-<端>.log`；普通告警与故障不受开发者开关控制。
- 客户端设置只更新 `DebugLogger.CLIENT`，服务端设置只更新 `DebugLogger.SERVER`；内置服务器也分别读取两端配置，不允许相互覆盖。
- **配置写错会直接崩服**：这是刻意行为（见 [§4.3](#43-文件存放规范强制)）。模组会先把坏文件改名成 `<原名>.error` 保留现场，再在原路径生成一份默认配置，然后打印「文件 / 位置 / 原因 / 隔离到哪 / 已重建哪个」并退出。照着新生成的默认文件把 `.error` 里的改动搬回去即可。
- **新开服会自动生成完整默认配置**：`global_settings.json` 不存在时由 `DefaultSettingsWriter` 一次性写出全部模块分节，不需要先跑一遍再看有哪些键。

### 编码坑点
- **配置 / 数据文件路径必须走 `ModPaths`**：不要再写 `FabricLoader.getInstance().getConfigDir().resolve("youzaiworldcore")`。新模块的配置分节名同时也是它在 `data/` `backup/` `temp/` 下的文件夹名，先在 `GlobalSettings` 里登记常量。
- **不要凭旧版本 API 记忆写代码**：26.x 与 1.21.x 差异极大，26.x 各小版本之间也有破坏性变更。用 `Identifier` 而非 `ResourceLocation`；不确定的签名一律先 `javap` 核对（[§5.3](#53-反编译原版-jar)）。
- **新增 Mixin 忘记登记 JSON** 是最常见的"改了没反应"原因。
- **JEI / 精妙背包兼容层必须检查实际变换**：运行 `python3 -B tools/verify_yzui_mod_mixins.py --java-home <JDK25目录>`，确认目标与适配逐个合并，并核验背包背景/正文作用域、JEI 搜索单外框/单正文和制作途径输入。多目标 Mixin 的 Shadow 必须显式 `remap = false`；类级的 `@Mixin(remap = false)` 不能替代该要求。工具只编译隔离检查及兼容类，不打包模组或启动游戏。
- **多语言必须同步**：`assets/youzaiworldcore/lang/` 下 10 个文件当前每个均为 738 行 / 736 个键，新增语言键需要 10 个文件全部补齐，否则部分语言下显示原始键名。
- **硬依赖不可缺**：版本范围以 `fabric.mod.json` 为准；JEI 与 MezzConfig 新增为两端必装，MezzConfig GUI 可缺失。JEI Mixin 仅登记在客户端配置，可选 GUI 使用 `@Pseudo`；详见 `docs/YZUI_JEI.md` 和 `docs/DEPENDENCIES_2026_12_06.md`。
- **物品模型自检**：客户端启动时 `ItemModelDefinitionValidator` 会校验物品模型定义文件是否存在，新增物品若日志报缺失，需补 `assets/youzaiworldcore/items/<id>.json`。
- **`src/main` 中禁止 client 类**：误引用会在服务端运行时抛 `NoClassDefFoundError`，且开发期客户端运行不报错，很难发现。
- **`@SuppressWarnings("null")`** 是既有约定而非疏漏，新类可沿用；但请勿用它掩盖真实的空指针风险。

### 目录与版本控制
- `run/`、`bin/`、`build/`、`.gradle/`、`minecraft_jar/`、`.idea/`、`.vscode/`、`.claude/`、`.workbuddy/`、`logo.txt` 均已 gitignore，勿提交。
- 版本号只改 `gradle.properties`；`fabric.mod.json` 中的 `${version}` / `${minecraft_version}` / `${loader_version}` / `${trinkets_version}` 由 `processResources` 自动展开。
- 服务端运行期文件生成在 `run/yzwc/server/`（开发期）与 `run/<world>/data/yzwc/`；客户端结构化配置在 `run/yzwc/client/global_settings.json`，日志在 `run/logs/`。

---

## 8. 参考资料

### 项目内文档
| 文件 | 内容 |
|------|------|
| [README.md](./README.md) | 完整功能清单（40+ 项）、指令树、权限节点表、网络数据包表、配方清单、项目结构 |
| [README.EN.md](./README.EN.md) | 上述内容的英文版 |
| [DESIGN.md](./DESIGN.md) | 菜单 UI 草稿设计、固定 AI 提示词、"必须在服务端测试"提示 |
| [邮件系统规划.md](./邮件系统规划.md) | 邮件系统完整设计文档 |
| `src/main/java/.../util/DebugLogger.java` | 日志体系权威说明（类顶部 Javadoc） |
| `src/main/java/.../luckperms/LuckPermsHelper.java` | 权限节点常量与鉴权用法示例 |
| `src/main/java/.../YouzaiworldCore.java` | 子系统注册时序总览 |
| `src/main/java/.../enchantment/ModEnchantments.java` | 自定义附魔 12 个 ResourceKey 定义 |
| `src/main/java/.../sound/ModSoundEvents.java` | 自定义 SoundEvent（音乐唱片） |
| `src/main/java/.../network/ModNetworking.java` | 48 个网络数据包的统一注册与服务端接收器 |
| `NOTICE.txt` / `LICENSE*.txt` | 第三方代码与字体（Noto Sans、FluentEmoji）授权说明 |

### 外部文档
- Fabric 开发文档：https://docs.fabricmc.net/
- Fabric API 源码：https://github.com/FabricMC/fabric
- Fabric Loom：https://github.com/FabricMC/fabric-loom
- Mixin 使用手册：https://github.com/SpongePowered/Mixin/wiki
- Minecraft Wiki（数据包/资源包格式）：https://zh.minecraft.wiki/
- LuckPerms API：https://luckperms.net/wiki/Developer-API
- Placeholder API (eu.pb4)：https://placeholders.pb4.eu/
- Trinkets：https://github.com/emilyalexandra/trinkets
- Fabric 版本查询：https://modmuss50.me/fabric.html
- 项目 Issues：https://github.com/Youzai-World-Team/YouzaiWorldCore/issues
