# No Chat Reports 功能迁移分析

状态：已按用户选择实现功能 1、2（强制剔除签名）、5、6（禁用并隐藏聊天举报）、7、8；实现位于原工作区 main 分支。

## 工作区与基线

用户最终指定直接在原工作区 `main` 实现。新工作区不再用于实现。同步时原分支 HEAD 为 `96bdf39a`，同时已同步全部 37 个已跟踪修改和 6 个未跟踪文件。

- 原仓库：`/home/zxabinbina/桌面/Project/YouzaiWorld/API_go/YouzaiWorldCore`。
- 新工作区：`/home/zxabinbina/桌面/Project/YouzaiWorld/API_go/.worktrees/YouzaiWorldCore-no-chat-reports`。
- 新分支：`feat/no-chat-reports-integration`，从 `96bdf39a` 创建。
- 原工作区仍在 `main`，原有未提交内容保留。
- 已将原工作区 37 个已跟踪文件的修改和 6 个未跟踪文件复制到新工作区，作为当前聊天功能的接入基线，未提交。
- 基线快照：`/tmp/youzai-no-chat-reports-analysis-_lr06ei1/baseline`，包含原有差异和未跟踪文件副本。
- 分析阶段新增内容仅为本分析文档。选定功能已在原工作区实现，配置及验证详见 [CHAT_PRIVACY.md](CHAT_PRIVACY.md)。

## 来源与版本

- 用户提供的源码包：`/home/zxabinbina/桌面/No-Chat-Reports-26.3-Unified.zip`。
- 压缩包注释中的源码提交：`ddbb6c45096a85665796b37a3b74eab5f9d23c31`。
- 源码版本：`MC26.3-v2.21.3`；Minecraft 26.3，支持 Fabric、Forge 和 NeoForge。
- 本项目当前版本：`5.21.1-indev`；Minecraft 26.3、Java 25、Fabric Loader 0.20.1。
- 来源项目：<https://github.com/Aizistral-Studios/No-Chat-Reports>，作者 Aizistral，源码许可证 WTFPL v2。
- 按本项目约定，在 YouzaiWorldCore 内原生实现所选行为，不引入 No Chat Reports、Cloth Config 或其多加载器平台层依赖；实现时注明参考来源。

## 可选功能

| 编号 | 功能 | 源码实际行为 | 对本项目的影响 |
| --- | --- | --- | --- |
| 1 | 服务端去除聊天签名 | 去除普通聊天和带签名聊天命令的签名；忽略客户端聊天会话公钥更新；运行时关闭强制安全档案；消除服务端日志的未验证标记 | 新增服务端保护配置及 Mixin；必须保留账户认证、频道路由、原版过滤与命令执行 |
| 2 | 客户端签名策略 | 全局或按服务器选择从不、始终、询问、按需；无密钥时不可签名；通过控制签名密钥管理器影响发送 | 新增客户端策略和连接会话状态；适配外部服务器拒绝无签名聊天时的处理 |
| 3 | 玩家消息转系统消息 | 将出站 `ClientboundPlayerChatPacket` 转为带聊天类型装饰的系统消息，原版客户端也可显示 | 必须保留前缀、正文、交互、过滤结果、私信范围及后台归档，防止消息被错误分类或重复归档 |
| 4 | 安全状态和标识 | 服务器状态 JSON 加入 `preventsChatReports`；客户端识别并显示服务器列表标识、聊天界面状态和策略切换 | 接入 YZUI 布局，避免与现有输入框、频道按钮冲突；状态应表示聊天签名保护能力 |
| 5 | 隐藏聊天标记及警告 | 可隐藏未签名、已修改、系统消息标记，以及“聊天消息无法验证”Toast | 与原版和 YZUI 显示路径协调；单独隐藏提示不会改变签名发送 |
| 6 | 举报和安全聊天控件 | 根据连接保护状态禁用聊天举报按钮，或始终隐藏；将“仅显示安全聊天”替换为关闭状态并禁用控件 | 在本项目保护策略下适配原版和 YZUI 的聊天设置及社交界面 |
| 7 | 禁用遥测 | 关闭 `Minecraft.allowsTelemetry`，提供禁用的 Authlib 遥测会话；可移除遥测按钮 | 属于独立客户端功能；本项目另有 YZUI 遥测分区，需同时适配 |
| 8 | 对端要求 | 服务端可在收到聊天会话更新时踢出客户端；客户端可拒绝未提供保护的服务器 | 上游服务端判定不是可靠的模组安装握手，若需要强制安装能力，应另行设计并明确判定依据 |
| 9 | Realms 提示及兼容 | 进入 Realms 前显示提示；Realms 连接强制允许签名；可跳过提示 | 需要适配本项目标题界面；Realms 的服务端行为不受本模组控制 |

说明：README 提及聊天加密及 `NCR-Encryption.json`，但本压缩包的 Java 源码、配置类和资源中没有相应实现，不能将其列为现有可迁移功能。

## 关键接入点

### 服务端聊天与归档

- `chat/StyledChatMessage.java` 当前经 `sendPlayerChatMessage` 发送，保留原版过滤和签名，并按 `ChatChannelRouter` 控制收件人。
- `mixin/chat/ServerGamePacketListenerImplMixin.java` 在 `getSignedMessage` 返回时绑定频道，异步过滤期间切换频道或维度不应改变收件范围。
- `mixin/chat/PlayerChatMessageMixin.java` 将自定义来源参数复制到 `withUnsignedContent`、`filter` 和 `removeUnsignedContent` 返回的新消息。
- 去签名若产生新的消息实例，也必须保留等级、称号、玩家悬停信息、频道和消息 ID 等附加参数。
- `ChatArchive.ensureMessageId` 已能为无签名消息生成 UUID；需要保证各收件人共享同一事件 ID。
- `mixin/chat/ChatArchivePlayerMixin.java` 在玩家消息发送路径记录归档；`SystemChatPacketMixin.java` 在系统消息路径设置来源并归档。
- 直接照搬上游的系统消息转换可能让两条归档路径同时触发，或者在绕过玩家消息路径后丢失来源、可见范围和事件 ID；实现前必须选定一致的处理位置。
- 本项目的聊天分类依据组件元数据，可以保留原始分类；转换时应完整保留组件，不能只保存 `getString()` 后重新拼接。
- 去除 Mojang 聊天签名不会删除服务器日志、YZUI 本次连接历史或本项目后台归档，归档开关和权限继续独立管理。

### 客户端聊天与设置

- `client/chat/ChatHudHistory.java` 保留本次连接的原始消息和分类，显示筛选与重复合并不应因转换受到破坏。
- `mixin/client/YzuiChatScreenMixin.java` 已处理输入、频道和自定义聊天布局；安全状态按钮应接入现有布局。
- `client/config/ClientGlobalSettings.java` 与 `ClientDefaultSettingsWriter.java` 负责客户端统一配置及完整默认值。
- `client/screen/YouzaiWorldCoreSettingsScreen.java` 与 `client/screen/options/UnifiedSettingsPage.java` 提供现有设置入口。
- `UnifiedSettingsPage` 直接创建遥测分区，`YzuiOptionsScreen.buildTelemetry` 直接构建遥测内容；仅移植上游的原版按钮拦截不足以适配本项目。
- 上游在构造阶段同步等待签名密钥；原生实现应结合本项目初始化时序，避免在界面或连接主线程等待网络结果。
- 客户端单独启用去签名时，外部服务器可以拒绝无签名聊天。若选择功能 2，需要明确默认策略和拒绝后的行为。

## 选定功能后的候选改动范围

以下为候选范围，具体文件、字段、默认值和行为在用户选择后确定。

| 区域 | 候选改动 | 触发条件 |
| --- | --- | --- |
| 服务端配置 | `GlobalSettings`、`DefaultSettingsWriter`、新增保护配置类 | 1、3、4 或 8 |
| 客户端配置 | `ClientGlobalSettings`、`ClientDefaultSettingsWriter`、新增策略/遥测配置类 | 2、4、5、6、7、8 或 9 |
| 初始化和重载 | `YouzaiworldCore`、`client/Client`、`command/ReloadCommand` | 按所选模块登记加载、连接清理及重载 |
| 服务端 Mixin | 新增聊天保护 Mixin，登记 `youzaiworldcore.mixins.json` | 1、3、4 或 8 |
| 客户端 Mixin | 新增客户端保护 Mixin，登记 `youzaiworldcore.client.mixins.json` | 2、4、5、6、7 或 9 |
| 消息链路 | 现有 `chat/` 和 `mixin/chat/` 中必要的参数、发送和归档适配 | 1 或 3 |
| 界面 | 现有 YZUI 聊天和设置入口，必要的社交/服务器列表/Realms 适配 | 2、4、6、7 或 9 |
| 网络注册 | `ModNetworking` / `network/ClientNetworking` 中必要的能力同步 | 需要可靠连接状态或强制对端能力时 |
| 文档与来源 | README 中英文版、聊天说明、保护说明、NOTICE；必要的许可证文本 | 所有实际移植功能 |
| 语言资源 | 当前全部 10 个语言文件同步新增键及占位参数 | 新增用户可见文本时 |

配置路径沿用项目统一存放层：服务端 `yzwc/server/config/global_settings.json`，客户端 `yzwc/client/global_settings.json`。不生成上游 `config/NoChatReports/` 目录。

## 验证安排

- 本阶段仅执行源码与仓库检查，没有执行模组构建或游戏运行。
- 实现前使用原仓库已有的 `minecraft_jar/26.3/26.3.jar` 核对所选功能的真实字段、方法及注入点。
- 按实际改动执行现有 `verify_chat_messages.py`、`verify_chat_runtime.py` 和 `verify_yzui_chat.py` 中相关隔离回归；必要时增加针对签名策略、消息转换、归档去重和真实 Mixin 变换的验证。
- 新工作区未复制被忽略的 Minecraft JAR、IDE 和 Gradle 缓存；隔离检查可显式引用原工作区已有的真实依赖，不需要下载或运行上游项目。
- 遵循本项目约定，AI 不执行整包 Gradle 构建。实际联机验收应覆盖选定的两端安装、原版客户端或外部强制签名服务器场景。

## 待选择

1. 保留上表哪些功能编号。
2. 使用范围：悠哉两端均安装、允许原版客户端，或客户端也用于其他服务器。
3. 若选客户端签名策略，再根据使用范围明确默认策略；若选系统消息转换或对端要求，明确启用条件。

选定后先呈现具体改动清单，再开始实现。
