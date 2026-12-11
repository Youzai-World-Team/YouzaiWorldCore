# Minecraft Java 26.4 升级与验证记录

核验日期：2026-12-11。升级分支：`upgrade/minecraft-26.4`；26.3 基线提交：`eb2d25c4`。
本模组版本为 `5.18.0-indev`，仅声明支持 **Minecraft Java 26.4 正式版**。
Mojang 官方版本清单记录其发布日期为 2026-12-08；没有使用 26.4.1 候选版。

## 依赖与构建工具

以下为核验时最新的 26.4 兼容发布物。游戏本体使用正式版，部分依赖目前只有预发布版。
版本属性集中在 `gradle.properties`，Gradle 版本由 wrapper 固定。

| 项目 | 当前版本 | 状态 / 来源 |
|---|---|---|
| Minecraft | 26.4 | Mojang 正式版 |
| Java | 25 | 编译和运行要求 |
| Gradle | 9.9.4 | 官方 wrapper，带 SHA-256 校验 |
| Fabric Loom | 1.20.1 | Fabric Maven |
| Fabric Loader | 0.20.1 | Fabric Meta；原版本已最新 |
| Fabric API | 0.169.3+26.4 | Fabric Maven / Modrinth |
| Trinkets Updated | 4.3.1+26.4 | Nucleoid / Modrinth |
| Placeholder API | 3.3.0+26.4 | Nucleoid / Modrinth |
| ModMenu | 22.0.0-rc.1 | Terraformers / Modrinth；预发布 |
| GeckoLib | 5.6-alpha-1 | Cloudsmith / Modrinth；Alpha |
| Moog's Structure Lib | 4.1.1-fabric-26.4 | Modrinth |
| Jade | 26.4.1+fabric | Modrinth；可选 |
| JEI | 32.2.0.2 | BlameJared / Modrinth；Beta |
| MezzConfig | 0.7.3 | BlameJared / Modrinth；Beta |
| MezzConfig GUI | mc26.4-0.6.6 | BlameJared / Modrinth；Beta，客户端可选 |
| LuckPerms API / 运行模组 | 5.5 / 5.5.95 | Lucko / Modrinth；API 原版本已最新 |
| SQLite JDBC | 3.55.0.0 | Maven Central；内置 |
| Fabric Permissions API | 0.7.2 | Maven Central；内置，原版本已最新 |
| Reflect / unchecked | 1.6.4 / 1.9.2 | Maven Central；原版本已最新 |
| ASM | 9.11.1 | Maven Central；原版本已最新 |
| ZXing / JLayer / jFLAC | 3.5.4 / 1.0.1 / 1.5.2 | Maven Central；原版本已最新 |
| Forge Config API Port | 26.4.1 | Modrinth；开发运行目录 |
| Fabric Language Kotlin | 1.14.4+kotlin.2.5.0 | Modrinth；开发运行目录 |
| Ixeris | 4.7.0+26.4-fabric | Modrinth；开发客户端 |
| Prickle | 26.4.0.1 | Modrinth；开发运行目录 |
| Enchantment Descriptions | 26.3.0.2 | 上游最新仍为旧版；元数据允许 >=26.3，保留但未启动验证 |

`fabric.mod.json` 对 Minecraft 使用精确版本 `26.4`；Trinkets 范围为
`>=4.3.1+26.4 <4.4`，JEI 范围为 `>=32.2.0.2 <33`。
Central 同内容镜像用于解决当前网络的 HTTP 403 和新版 POM 父项解析问题。

主要核验来源：

- [Mojang 版本清单](https://piston-meta.mojang.com/mc/game/version_manifest_v2.json)
- [Fabric Loader 26.4](https://meta.fabricmc.net/v2/versions/loader/26.4)
- [Fabric API Maven](https://maven.fabricmc.net/net/fabricmc/fabric-api/fabric-api/maven-metadata.xml)
- [Fabric Loom Maven](https://maven.fabricmc.net/net/fabricmc/fabric-loom/maven-metadata.xml)
- [Gradle 当前版本](https://services.gradle.org/versions/current)
- [Modrinth API](https://docs.modrinth.com/api/)：筛选 Fabric 和 26.4，并读取文件校验值
- [Nucleoid Maven](https://maven.nucleoid.xyz/)、[BlameJared Maven](https://maven.blamejared.com/)

原始依赖元数据、选定文件与下载记录保留在本地 `.tmp_decompile/upgrade-26.4/`，不纳入版本控制。
官方客户端 JAR 的 SHA-1 为 `4c2bf9e253762186ec9d85a4583ace96caa2a82e`，下载后已核对。

## 源码迁移

- GUI 入口使用 `GuiGraphicsExtractor` 的鼠标位置、帧参数；管线改为 `GuiPipeline`。
  GUI 动画临时变换逻辑鼠标坐标，并在 `finally` 恢复，保留原有点击和悬停坐标关系。
- 地图、皮肤和音乐封面改为 `DynamicImageTexture` / `TextureManager.registerProvider`。
  提供器保存像素副本，支持资源重载、GPU 更新和纹理释放。
- 命令解析与补全使用新的 `ParseBox`、`SuggestionBox` 和 `SuggestionContext`。
  `CommandPermissions` 保留原有 OP 等级回退；`CommandExecution` 通过新执行管线取得菜单需要的结果。
- 记分板、trigger、团队及通配符补全更新到新版接口，继续使用现有维度池过滤逻辑。
  登录账户 accessor 更新为 `resolvedUserProfile`。
- 方块声音使用 `BlockSoundSets` 资源键；已移除的部分原版音效通过 `VanillaSoundEvents` 保留标识。
  唱片机循环注入 `tickWithRecord`，发射器骨粉甘蔗逻辑适配 `GrowPlantDispenseBehavior`。
- 渲染器和菜单改用 `BuiltInClientRegistries`；猫渲染器在创建渲染器映射后替换，避免重复注册。
- 容器高亮、边框和创造物品分组适配 `SlotWidget`；创造分组注入真正展示物品的 `showTab`。
  新的工作站精灵 Mixin 覆盖屏幕和子控件，配方书、附魔按钮、HUD 与 Tab 注入点同步迁移。
- 字体资源包格式更新到 104；窗口标题和 Tab 页脚读取当前游戏版本，显示 26.4。
- 精妙背包兼容代码保留必要的编译适配；缺失目标由 `@Pseudo` 跳过，其联动行为未作验证。

## run/mods 替换记录

旧目录中的 **20 个 JAR** 已完整备份到 `run/mods-before-26.4-20261211.zip`。
逐项替换原因保存在 `run/mods-update-26.4.json`，配置子目录保留。
当前加载目录共有 **16 个 JAR**：14 个更新、1 个新增 GeckoLib、1 个保留最新 Enchantment Descriptions。
具体版本见上表中的运行模组；Fabric Loader 由启动环境安装，不放入 `run/mods`。

以下 5 个扩展已从加载目录移出，原文件均保留在备份中：

| 扩展 | 原版本 | 原因与测试范围 |
|---|---|---|
| Sophisticated Backpacks | 3.24.1.5-fabric-26.3 | 上游暂无 26.4 发布物，原 JAR 精确限定 26.3；背包及饰品联动未测试 |
| Sophisticated Core | 1.2.10.9-fabric-26.3 | 上游暂无 26.4 发布物，原 JAR 精确限定 26.3；其控件适配未测试 |
| Multiverse | 0.6.1+26.3 | 上游暂无 26.4 发布物，原 JAR 限定 26.3；第三方多世界联动未测试 |
| Advancement Plaques | 1.7.3 | 旧 JAR 引用 26.4 删除的绘制管线类型，暂无适配版；通知展示未测试 |
| Iceberg | 1.4.3.1 | 旧 JAR 引用 26.4 删除的绘制管线类型，暂无适配版 |

发行 JAR 位于 `build/libs/YouzaiWorldCore-5.18.0-indev.jar`。
开发环境由 Loom 加载 Core 源集，未将发行 JAR 再放入 `run/mods`，避免重复加载。
这里的 `run/mods` 是仓库内开发目录。

## 已完成验证

按用户的低内存要求，最终检查串行执行，不启动客户端、服务端或联机会话。
Gradle 堆限制为 256 MB，轻量 Java 回归使用 128 MB；堆上限不等于进程总内存上限。

| 检查 | 结果 | 本地证据 |
|---|---|---|
| 26.3 基线构建 | 通过 | `baseline-build.log` |
| 26.4 编译、打包与 AccessWidener 校验 | 通过；最终产物包含最后的版本文案和悬停修复 | `build-final-low-memory.log` |
| 服务端 Mixin 实际变换 | 58 个目标、91 项适配通过；3 项精妙背包适配跳过 | `server-mixins3.log` |
| 客户端 Mixin 实际变换 | 首轮 150 个目标、210 项适配通过；创造界面失败项修复后单独通过 1 个目标、1 项适配 | `client-mixins3.log`、`creative-final.log` |
| 动态光源回归 | 3042 项断言通过；核验真实 26.4 三个 Mixin 目标与方块/流体调用链 | `dynamic-lights-final.log` |
| AFK 回归 | 95 项断言通过，覆盖实际状态机、配置和输入追踪 | `afk-final.log` |
| 日志与配置 | 61 项日志行为、35 项实际配置读写通过 | `logging-final.log` |
| Java 语法 | 当时全部 954 个 Java 文件解析通过；最后源码修改由最终构建覆盖 | `logging-final.log` |
| 交付检查 | 元数据版本及依赖展开、运行 JAR 清单/校验值、备份可读性、diff 空白检查通过 | `delivery-checks.log` |

以上日志均位于 `.tmp_decompile/upgrade-26.4/`。客户端 Mixin 结果是首轮加修复项复测的合计，
没有在内存限制后再次全量运行；跳过的精妙背包目标不计为验证成功。
动态光源断言使用测试边界替身，没有启动游戏。

这些检查验证了编译兼容、注入目标及部分既有逻辑的回归。
**尚未验证游戏启动、实际 UI/纹理/动画展示、世界加载、服务端玩法、联机与全部第三方联动。**
因此不能据此承诺所有原功能的游戏内表现完全不变。后续有足够资源时，再按对应功能文档进行服务端和客户端验收。

## 低内存复现

使用 JDK 25，在仓库目录运行；依赖已缓存时可离线构建：

```bash
./gradlew --offline --no-daemon --max-workers=1 \
  '-Dorg.gradle.jvmargs=-Xmx256m -XX:MaxMetaspaceSize=160m -XX:ReservedCodeCacheSize=32m -XX:+UseSerialGC' \
  build exportVerificationClasspath
```

本次使用 `.tmp_decompile/upgrade-26.4/gradle-home` 作为独立的 `GRADLE_USER_HOME`，
避免与 IDE 的 Loom 缓存锁冲突。该目录含用户缓存的链接，清理时不要递归删除链接目标。
复用本机导出的实际 classpath 可避免测试脚本读取尚未刷新的 IDE 依赖。

需要复测单个 Mixin 时，可使用以下独立工具；默认堆限制为 256 MB，无需启动游戏：

```bash
python3 -B tools/verify_minecraft_mixins.py --side client \
  --target net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen \
  --java-home <JDK25目录>
```

不要在低内存机器同时运行构建、全量 Mixin 检查与游戏。
