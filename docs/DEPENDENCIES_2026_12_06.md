# Minecraft 26.3 依赖更新记录

2026-12-06 联网核对 Fabric 元数据、Modrinth 的 Fabric/26.3 发布列表、官方 Maven 元数据与 Gradle 当前稳定版。版本集中在 `gradle.properties`；Minecraft 目标继续为 26.3，Java 为 25。

| 依赖 | 当前版本 | 本次处理 |
| --- | --- | --- |
| Fabric Loader | 0.20.1 | 已为最新，保留。 |
| Fabric API | 0.169.0+26.3 | 从 0.166.2 更新；最新发布为 beta。 |
| ModMenu | 21.0.2 | 从 21.0.1 更新。 |
| Moog's Structure Lib | 4.1.0-fabric-26.3 | 从 3.4.2 更新；模组元数据版本为 4.1.0+fabric。 |
| Placeholder API | 3.2.0+26.3 | 已为最新，保留。 |
| Trinkets Updated | 4.2.1+26.3 | 已为最新，保留维护分支的版本与模组 ID。 |
| GeckoLib | 5.5.7 | 已为最新，保留。 |
| Jade | 26.3.5+fabric | 已为最新，继续可选。 |
| JEI | 31.25.0.136 | 新增两端必装依赖；最新发布为 beta。 |
| MezzConfig | 0.7.1 | JEI 必需的两端配置运行库；最新发布为 beta。 |
| MezzConfig GUI | mc26.3-0.6.6 | 开发客户端加载，发行安装可选；模组版本为 0.6.6，最新发布为 beta。 |
| Fabric Permissions API | 0.7.2 | 从 0.7.0 更新，继续内置。 |
| LuckPerms API | 5.5 | 最新 API；运行期 LuckPerms 为可选依赖。 |
| Reflect / unchecked | 1.6.4 / 1.9.2 | 最新，继续内置。 |
| ASM / ASM Tree | 9.11.1 | 最新，仅编译使用，运行期由 Loader 提供。 |
| SQLite JDBC | 3.54.1.0 | 最新，继续内置原生驱动。 |
| ZXing / JLayer / jFLAC | 3.5.4 / 1.0.1 / 1.5.2 | 最新，版本移入属性，继续内置客户端解码库。 |
| Gradle Wrapper | 9.9.3 | 从 9.8.2 更新；发行包与 Wrapper JAR 的官方 SHA-256 已核对。 |
| Fabric Loom | 1.19.7 | 从 1.19-SNAPSHOT 改为最新稳定版；1.20.0-alpha.36 属于下一系列预发布。 |
| Foojay Resolver | 1.0.0 | 最新稳定版，保留。 |

## 来源

- [Fabric Loader 26.3](https://meta.fabricmc.net/v2/versions/loader/26.3)、[Fabric Loom Maven](https://maven.fabricmc.net/net/fabricmc/fabric-loom/maven-metadata.xml)
- [Gradle 当前稳定版](https://services.gradle.org/versions/current)
- [JEI](https://modrinth.com/mod/jei/versions)、[MezzConfig](https://modrinth.com/mod/mezzconfig/versions)、[MezzConfig GUI](https://modrinth.com/mod/mezzconfiggui/versions)、[官方 Maven](https://maven.blamejared.com/)
- [Fabric API](https://modrinth.com/mod/fabric-api/versions)、[ModMenu](https://modrinth.com/mod/modmenu/versions)、[结构库](https://modrinth.com/mod/moogs-structure-lib/versions)、[Placeholder API](https://modrinth.com/mod/placeholder-api/versions)、[Trinkets Updated](https://modrinth.com/mod/trinkets-updated/versions)、[GeckoLib](https://modrinth.com/mod/geckolib/versions)、[Jade](https://modrinth.com/mod/jade/versions)
- Maven Central 中各内置库的 `maven-metadata.xml`；[Foojay 插件](https://plugins.gradle.org/plugin/org.gradle.toolchains.foojay-resolver-convention)

## 兼容与验证

JEI/Mezz 的 Gradle 声明关闭传递依赖，避免发行 JEI JAR 与其 common/lib/gui 拆分模块重复。`fabric.mod.json` 的最低版本与属性同步，JEI 限制在 31 系列、MezzConfig 限制在 1.0 之前。可选配置 GUI 只通过 Pseudo 和通用 Minecraft 类型桥接，不进入服务端源码。

本地 `run/mods` 已同步替换 Fabric API、ModMenu 和结构库，并加入 JEI、MezzConfig 及可选 GUI。旧 JAR 已在工作区外的临时目录备份，目录不含重复版本。这些开发运行文件不提交到 Git。

新的实际依赖已通过 **910 个 Java 文件、0 个类型错误**的源码分析和 **61 项**运行期接口回归。JEI 检查覆盖 **12 个 Mixin、25 项签名/字段/调用、21 个可伸缩背景**，以及 **300 组随机排除区域**的逐像素裁切检查、嵌套作用域和异常恢复。已有精妙背包与工作方块适配另做离线回归。未代为构建模组或启动游戏，实际 Mixin 变换与两端联机验收见 [JEI 验收说明](YZUI_JEI.md)。

Gradle 9.9.3 / Loom 1.19.7 的客户端与服务端依赖解析报告均通过，JEI/Mezz 各出现一份，未引入 JEI common/lib/gui 拆分模块；服务端依赖范围不包含 MezzConfig GUI。这项检查只执行 `dependencies`，没有执行编译、打包或游戏启动。

## 本地 Gradle 导入 HTTP 403 修复

当前网络请求 Maven Central 的 `repo.maven.apache.org` 和 `repo1.maven.org` 都返回 403，导致 `me.lucko:fabric-permissions-api:0.7.2` 解析失败，VS Code 显示 0 个任务。版本实际存在，Java 的 Unsafe/native-access 警告并非该配置失败的原因。

`build.gradle` 已为 `me.lucko` 增加 `exclusiveContent`，使用 `https://maven-central.storage-download.googleapis.com/maven2/` 专用镜像，阻止 Loom 和项目的其他 Central 仓库提前尝试这个组。坐标和版本保持不变，VS Code 与命令行不再需要临时 init script。镜像的 POM、Gradle module 元数据和 JAR 均返回 HTTP 200，SHA-256 与本地已有缓存逐项一致。

使用日志中的 VS Code Java `25.0.4.1-linux-x86_64` 验证通过：

- `./gradlew help --console=plain`：项目配置成功，23 秒完成。
- `./gradlew dependencies --configuration mainRuntimeDependencyResolve --console=plain`：服务端依赖报告成功，9 秒完成。
- `./gradlew dependencies --configuration clientRuntimeClasspath --console=plain`：客户端完整运行依赖报告成功，12 秒完成。

两端报告都包含 `me.lucko:fabric-permissions-api:0.7.2`，没有 `FAILED` 依赖。仅验证配置和依赖，没有执行 Java 编译或打包。VS Code 中刷新 Gradle Projects View 后重新运行构建；无需清空 Gradle/Loom 缓存。
