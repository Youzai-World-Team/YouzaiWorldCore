# YouzaiWorldCore — 悠哉世界核心模组

<p align="center">
  <img src="https://mcyzw.top/images/banner.webp" alt="Banner">
</p>

<p align="center">
  <a href="https://github.com/Youzai-World-Team"><img src="https://img.shields.io/badge/Organization-Youzai_World_Team-blue?style=for-the-badge&logo=github" alt="Organization"></a>
  <a><img src="https://img.shields.io/badge/Minecraft-Java_26.3-brightgreen?style=for-the-badge&logo=minecraft" alt="Minecraft Version"></a>
  <a><img src="https://img.shields.io/badge/Mod_Loader-Fabric-orange?style=for-the-badge" alt="Mod Loader"></a>
  <a><img src="https://img.shields.io/badge/License-Apache_2.0-green?style=for-the-badge" alt="License"></a>
  <a href="https://nightly.link/Youzai-World-Team/YouzaiWorldCore/workflows/build/main/youzaiworldcore.zip"><img src="https://img.shields.io/badge/下载-最新构建-blue?style=for-the-badge&logo=githubactions" alt="Download Latest Build"></a>
</p>

<div align="center">

#### **简体中文** | [**English**](README.EN.md)

</div>

## 📖 项目概述

**YouzaiWorldCore** 是悠哉世界（Youzai World）Minecraft 多人服务器的核心玩法模组，基于 **Fabric** 框架开发，深度集成 **LuckPerms** 权限系统与 **Placeholder API**。模组为服务器提供完整的基础设施，涵盖账户认证、GUI 菜单、YZUI 界面系统（物品栏 / HUD / 配方书全面重绘）、自定义物品与方块、坐姿交互、维度池、传送锚点与传送卷轴、魔力系统、AFK 挂机检测、隐身管理、冒险等级与属性成长、附魔等级语言补丁、拾取显示、世界增强（带电苦力怕 / 末影龙掉鞘翅 / 末地传送门 / 监守者战利品 / 切石机伤害 / 试炼宝库无限领奖等）、宠物系统、物品高亮与边框、邮件信箱、自定附魔（12 个）、饰品槽集成与 YZUI 饰品交互、音乐唱片、Meme 画作、老吴贴贴彩蛋、Technoblade 纪念皇冠、配置导入导出、新手教程、聊天框位置优化等 40 余项核心能力。

### 目标用户群体

| 用户类型         | 说明                                                                                                |
| ---------------- | --------------------------------------------------------------------------------------------------- |
| **服务器管理员** | 通过命令和菜单管理系统，配置维度池、账户策略、宠物备份、邮件公告、事件开关等                        |
| **生存玩家**     | 使用悠哉系列工具、成就系统、传送锚点、坐姿交互、魔力法杖、宠物与属性成长、YZUI 界面与饰品槽进行游戏 |
| **模组开发者**   | 了解模组架构、扩展功能或贡献代码                                                                    |

> **版本说明**：本模组面向 Minecraft **Java 26.3**。26.1 起 Mojang 采用新的命名/源码规则，游戏 jar 已去除混淆，可直接反编译参考最新实现。

---

## ✨ 功能介绍

### 1. 账户认证系统

为离线模式服务器提供完整的密码认证，通过 Mixin 拦截实现未认证行为的全面限制。

- **密码安全**：Api 服务端使用 PBKDF2-HMAC-SHA256 加盐哈希，模组不保存或验证密码；5 次登录尝试上限
- **登录冷却/锁定**：失败 5 次后触发，默认冷却 300 秒（5 分钟）；支持永久锁定、限时冷却、永不锁定三种模式，管理员可通过命令解锁
- **连接认证**：玩家每次加入服务器都必须重新输入密码；登录后的短期令牌仅用于当前连接校验，断线即撤销
- **正版 UUID 登录**：服务器 `online-mode=false` 时，安装本模组的正版客户端会在登录阶段使用 Mojang 会话挑战完成验证；验证成功后玩家实体、账户数据、世界存档和其他按 UUID 保存的数据均使用 Mojang 分配的 UUID。离线客户端、未安装客户端模组或 Mojang 服务不可用时继续使用离线 UUID；服务器 `online-mode=true` 时沿用原版在线认证，不重复发起本模组查询
- **UUID 绑定规则**：正版验证成功后，Api 账户会固定为 Mojang UUID；已绑定正版 UUID 的账户名不会允许其他离线 UUID 登录，以避免账户数据在两种 UUID 之间来回漂移。旧离线 UUID 关联的外观、邮件引用、个人配置和世界数据不会自动迁移，请管理员在切换前自行备份并处理
- **位置保存/恢复**：登出时保存位置 → 传送至末地虚空；登录后精确保留位置恢复
- **登录大厅**：未认证玩家被限制在 `youzaiworldcore:login_hall` 自定义维度，Mixin 阻止移动、交互、攻击、聊天
- **登录/注册 GUI**：未认证玩家进入登录大厅时客户端自动弹出注册/登录界面（`RegisterScreen` / `LoginScreen`，用户名只读预填，支持 Enter 登入与断开连接），服务端经 `OpenAuthScreenPayload` 推送；Api 启用“注册需邮箱验证”后会自动进入 `RegistrationEmailScreen`，完成验证码发送、重发倒计时与校验注册；已绑定邮箱的账户可从登录页进入 `PasswordResetScreen`，验证绑定邮箱后重置密码
- **暂停菜单账户管理**：开启 YZUI 后，“账户管理”在暂停菜单的“选项”下一行；`AccountManagementScreen` 可更改密码、通过“当前密码 + 新邮箱验证码”换绑唯一邮箱，或经二次确认永久注销账户。敏感字段通过专用数据包发送且由服务端登录令牌再次鉴权，不进入聊天命令
- **隐身联动**：隐身状态下禁止执行登出、注销、改密等敏感操作
- **账户注销联动**：账户注销/删除时同时清空其邮件信箱（`MailManager.onAccountDeleted`）
- **自定义皮肤与披风**：离线账户完成认证后，按 Shift+F → 我的账户 → 装扮设置，查看 Api 已保存的模型和 PNG 展开图。点击「更改装扮」读取 `yzwc/client/config/cosmetic_module/` 中的 `skin.png`（宽臂）、`skin_slim.png` 或 `skin_silm.png`（细臂）和 64×32 的 `cloak.png`，预览后点击「应用」保存并同步给其他在线玩家。没有本地文件的项目保留已保存的装扮。正版账户通过同一入口打开 Minecraft 官网的装扮设置页。
- **皮肤与披风预览**：选项 → 界面外观 →「皮肤与披风预览」（ModMenu 的 Core 设置页也可进入），直接读取上述本地 PNG，在原地行走并自动旋转的 3D 模型上查看皮肤和披风；支持拖动/方向键旋转、临时隐藏披风、重新读取文件和打开文件夹。未连服、正版会话及关闭自定义外观同步时也可预览；预览不上传文件。缺失皮肤时使用当前/默认皮肤，文件损坏会单独提示，64×32 旧版皮肤按原版方式展开，关闭页面后释放预览纹理

### 2. GUI 菜单系统

Shift+F 菜单的首页和所有子页共用一层全屏遮罩。首页卡片显示邮件、等级与称号状态，可直接在菜单内查看收件箱和管理称号。

| 菜单 ID        | 名称     | 说明                                                 |
| -------------- | -------- | ---------------------------------------------------- |
| `main`         | 主菜单   | 切换世界、邮件、地图、玩家资料、等级、称号；底部设置与更多入口 |
| `switch_world` | 切换世界 | 8 个维度池入口，显示服务端世界信息与切换结果 |
| `settings`     | 设置     | 聊天配色、物品高亮、双开门、伤害跳字；提供客户端设置与外观入口 |
| `about_me`     | 关于我   | 3D 玩家模型渲染、ID、加入/游玩时间                   |

**快捷键**：`Shift + F` 打开主菜单。

**管理菜单**：管理员可进入「更多功能 → 管理」查看在线人数，并打开邮件发布与已发送邮件管理、查询维度池／锚点／AFK 玩家／登录冷却、配置全局事件和查看玩家数据备份。「服务器维护 → 全局事件」可直接切换九个全局事件，并在「参数设置」中保存天然带电苦力怕的生成概率和老吴贴贴的冷却秒数。界面以服务端返回的配置为准。维度池、锚点、AFK、登录冷却与备份查询使用聊天栏，执行配置重载前需确认。入口需要原版 OP 4 或 LuckPerms 的 `youzaiworldcore.admin.menu`，各工具仍检查对应模块的权限。管理菜单需要客户端和服务端同时更新。

**返回与关闭**：Esc 优先收起弹窗或返回上一层，首页 Esc 回到游戏；× 明确退出。邮件编辑有丢弃确认，调整窗口保留输入。世界菜单客户端与服务端需同时更新。操作和验收说明见 [游戏菜单文档](docs/YZUI_INGAME_MENU.md)。

#### 称号系统

- 在 **Shift+F → 称号** 子页查看当前佩戴状态，点选称号即可佩戴。列表随窗口高度自动分页，悬停可查看完整名称。底部固定显示「不佩戴任何称号」和翻页按钮，按 Esc 返回首页。
- **注册默认称号**：新开服后首次完成注册的账户自动获得并佩戴「萌新求饶」；已有账户不回填，管理员回收后也不会因普通账户更新而重新发放
- **管理员称号**：LuckPerms 节点 `youzaiworldcore.admin.junior` / `.middle` / `.senior` 分别对应初级、中级、高级管理员称号，只授予玩家命中的最高一级；未安装 LuckPerms 时，原版管理员权限等级玩家获得全部三级管理员称号。称号仅为外观，不会反向授予任何命令权限
- **显示位置**：聊天、Tab 列表、实体名称牌与菜单统一显示 `{称号}`，例如 `{萌新求饶}`；不佩戴时隐藏称号。聊天和私信中位于 `Lv.等级·` 之后、玩家代号之前；Tab 显示在 AFK 标记与玩家名左侧；实体名称牌下方使用独立渲染状态，不创建或修改原版记分板目标
- **文字称号**：称号只使用普通文字，支持颜色、加粗和斜体；已移除贴图类型、图片资源标识、字体字符与称号 PNG 资源
- **Api 权威数据**：称号目录、玩家授权来源与当前佩戴状态保存在 Api 服务端 SQLite；Minecraft 服务端通过 HMAC 接口在登录、注册完成、手动刷新和每 60 秒周期同步。后台「玩家称号」页可创建/编辑/启停称号、手动给予或回收，以及修改玩家佩戴状态；注册、手动、权限三种授权来源相互独立
- **更新与兼容**：Api 升级会保留已有称号、授权与佩戴记录，并将旧贴图称号转换为文字；选择不佩戴后，普通同步不会重新自动佩戴。文字称号同步包已移除图片字段，客户端和 Minecraft 服务端需同时更新

#### 聊天消息样式

- **YZUI 聊天**：临时消息区域支持固定位置／弹幕，背景仅覆盖每条文字；固定模式合并重复并在两分钟无新消息后清空。按原版聊天／命令绑定打开全屏两栏界面，可选全体、世界（维度池）、维度、指令和玩家私聊；消息气泡区分左右，头像旁显示姓名与弱化的等级、称号，系统提示居中。支持双搜索框、空输入回看发送历史、受伤立即关闭并恢复草稿、`<item>` 原版物品悬停及频道范围内 `@玩家名` 提醒。临时排版精简为姓名与正文，默认柔和纯色。本次连接保留 2000 条原始历史，服务端继续异步归档到 API。见 [操作、归档与验收](docs/YZUI_CHAT.md)。

| 类型 | 显示格式 |
| --- | --- |
| 玩家普通聊天 | `[聊天]\|Lv.16·{管理员}zxabinbina >> Hello World!` |
| `/tell`、`/msg`、`/w` 私信 | `[私信]\|Lv.16·{管理员}zxabinbina >> Hello World!` |
| `/say`、`/tellraw` 及命令反馈 | `[游戏]\|Server >> Hello World!` |
| 模组提示 | `[模组]\|YouzaiWorldCore >> Hello World!` |
| 成就、目标及挑战 | `[成就]\|Lv.16·{管理员}zxabinbina >> 达成进度 [钻石！]` |
| 加入服务器 | `[加入]\|Lv.16·{管理员}zxabinbina >> 加入了服务器` |
| 死亡 | `[死亡]\|Lv.16·{管理员}zxabinbina >> zxabinbina 被骷髅射杀` |
| 退出服务器 | `[退出]\|Lv.16·{管理员}zxabinbina >> 退出了服务器` |

- 等级取自服务端冒险等级；称号为空时省略称号，等级后的 `·` 保留，再接玩家代号。私信双方使用实际发送者身份；游戏命令使用当前执行者，包括 `/execute as` 切换后的实体
- 新聊天界面默认**柔和纯色**，等级与称号放在姓名下方，临时消息只显示姓名和正文。`/yzwc chat_style gradient` 可选淡雅渐变，`/yzwc chat_style plain` 使用纯色；原始消息的结构化来源、资料悬停和正文样式继续保留。无参数查询当前方案，配置保存于本机 `chat_style_module.style`，无需 OP 权限
- 正文按原文显示，保留模组消息、`/tellraw` 等正文及翻译参数的原有颜色和交互样式；未染色正文使用默认色，切换配色只重染前缀。聊天里的文本标签和占位符不会展开。相同来源、相同内容和样式的连续消息合并为一条，第二次起在末尾显示 `[!2]`、`[!3]`；原始历史和私信投递范围保留；聊天保护开启时剔除签名。私信目标包含自己时省略额外回执，自发自收每次只计数一次
- 模组来源通过 Fabric 目录和 Mixin 来源标记识别；普通无来源系统通知使用 `Server`。界面重排保留计数，清空聊天后重新计数，动作栏消息保持独立
- 游戏发布者使用橙色或橙金渐变，模组名使用蓝色或蓝紫渐变；两套方案的重复计数统一使用青色 `#2DD4BF`
- 玩家名支持资料悬停：显示发送消息时的玩家名、冒险等级、升级经验进度、佩戴称号和游戏模式。聊天、私信、事件、玩家游戏消息和私信回执收件人均支持；换色、换行和历史重绘保留资料卡
- `/tell`、`/msg`、`/w` 发送后在聊天栏确认“已发送给某玩家”，给自己发送也有确认；多目标合为一条，回执不打断私信正文的重复计数
- 成就、加入、死亡、退出分别使用金色、绿色、红色和灰蓝色标签；首次加入有欢迎语，改名加入保留旧名。成就名称保留原色和悬停说明，死亡保留完整原版死因，现有自定义事件正文模板继续生效
- 排版固定，旧 `chat_format` 和私信模板不再读取；`chat_format_module.enabled` 控制四类事件样式。使用新 `youzaiworldcore:chat_line` 聊天类型，客户端和服务端配套更新。实现与验收见 [聊天消息文档](docs/CHAT_MESSAGES.md)

#### 侧边栏与 Tab 列表

- **侧边栏**使用内置薄荷绿模板，中英文标题交替播放。正文显示欢迎语、维度、日期时间、在线人数、TPS／MSPT、个人延迟及游玩地址。
- **Tab 列表**使用彩虹抬头，显示在线人数与人数上限。页脚显示交流群号、游玩地址、`fabric 26.3`、TPS 和个人延迟。
- 两者的服务端模板与动画节奏均固定。旧版 `sidebar_module` 和 `tablist_module` 分节可从 `global_settings.json` 删除。

#### 聊天保护与遥测

- 默认强制剔除两端聊天签名，接受无签名聊天，保留玩家聊天包、频道、私信范围、过滤结果及后台归档。
- 两端默认要求兼容的聊天保护，通过连接能力握手验证；客户端没有允许签名的服务器例外。
- 隐藏聊天验证标记与警告，隐藏并禁用聊天举报按钮，适配“仅显示安全聊天”；独立禁用 Mojang 遥测并隐藏原版和 YZUI 遥测入口。
- 配置及验证见 [聊天保护说明](docs/CHAT_PRIVACY.md)。本功能参考 No Chat Reports，无需另装目标模组。

### 3. 标题界面改造

通过 `TitleScreenMixin` 对 Minecraft 主菜单进行了全面改造：左侧面板自定义按钮（加入服务器 `play.mcyzw.top` / 选项 / 退出游戏）、右侧公告 + 更新信息块（标题/版本/时间/内容/下载/忽略按钮，含淡入动画）、渐变背景（`GradientBackgroundUtil`）、Mojang Logo 替换为自定义资源，以及开发者模式下的测试页按钮。「加入服务器」在检测到强制更新时拦截并弹出 `ForcedUpdateScreen`。

- **线上公告**：Api 后台「Core 公告」页（`/core-announcement`）可编辑标题、副标题和多行纯文本正文。标题页独立读取公开接口 `https://api.mcyzw.top/api/announcement/core`，无需连服或 Api 密钥，每 60 秒异步检查一次；获取失败保留本次运行已获取的公告，无缓存或后台停用时显示内置多语言公告。待处理更新优先显示，公告不受更新检查开关影响；关闭 YZUI 后使用原版标题页。
- **滚动与刷新**：正文自动换行，支持鼠标滚轮和 PageUp / PageDown / Home / End。公告内容改变后滚动位置重置；重复获取相同内容时保留阅读位置。
- **空配置启动**：`options.txt` 不存在或为空时，默认使用简体中文（`zh_cn`）并跳过原版欢迎页；已有配置中的语言选择继续生效，模组自身的欢迎导览仍正常显示。

### 4. 窗口定制化

- **自定义窗口图标**：运行时通过 Java ImageIO 加载 `jar_icon.png` 替换任务栏与标题栏图标
- **自定义窗口标题**：`WindowTitleMixin` 拦截 `Window.setTitle()`，标题替换为 `Youzai World Server · Wanderer v<版本> | [Minecraft JAVA 26.3]`
- **退出确认**：`MinecraftQuitMixin` 劫持窗口关闭事件，点击标题屏「退出游戏」或窗口 X / Alt+F4 时弹出确认对话框（`QuitConfirmationScreen`），确认后才真正退出
- **原地重生**可在配置允许的维度每次固定消耗 2 级原版经验，在死亡坐标复活，保留物品栏和守护之心，并获得 10 秒抗性 V。各池独立记录成功次数，旧账户累计次数导入生存池。配置位于 `yzwc/server/config/global_settings.json` 的 `respawn_module` 分节，默认仅对 `survival_world_pool` 维度池开启。

### 5. 悠哉系列工具与物品

一套全新的矿物与工具系列，等级对标钻石工具（耐久 1800，挖掘速度 8.0，附魔等级 10）。

| 物品                | 特殊效果                                                                     |
| ------------------- | ---------------------------------------------------------------------------- |
| **悠哉铲 / 悠哉镐** | 潜行挖掘连锁前方 6 个同类方块                                                |
| **悠哉锄**          | 潜行使用耕 3×3 区域                                                          |
| **悠哉剑**          | 4% 概率触发暴击，伤害翻倍                                                    |
| **悠哉斧**          | 跳劈对 3 格范围内敌人造成 50% 横扫伤害                                       |
| **守护之心**        | 携带时死亡不掉落物品（Mixin 实现），每次消耗 1 个；剩余 10/5/3/2/1 时警告    |
| **凭虚法杖**        | 右键切换飞行，每秒消耗 1 点耐久（最大 600），每 5 秒消耗饥饿值；耗尽自动关闭 |
| **烈焰法杖**        | 用 3 个烈焰锭和 2 根烈焰棒合成。按住右键 3 刻后松开发射光束，每发消耗 10 魔力，对沿途每个目标造成 2 点基础伤害。继续蓄力不会增伤，命中不会点燃目标 |
| **天星法杖**        | 用 1 颗下界之星、2 片紫水晶碎片和 2 根末地烛合成。召唤陨石攻击半径 10 格内的目标，每次消耗 60 魔力 |
| **变GAY法杖**       | 右键发射 `gay` 文字弹。命中的生物或玩家戴上彩虹帽、穿上彩虹衣，头顶出现 `GAY` 和指向目标的下箭头。装扮持续 30 秒，再次命中刷新时间。冷却 0.5 秒，不耗魔力，不造成伤害，保留原装备。[离线模型预览](docs/images/gay-staff.png) |
| **67 法杖**         | 右键发射 `67` 文字弹。命中的玩家或实体会掌心朝上，交替托起 6 和 7，持续 6.7 秒，再次命中刷新时间。第一人称也能看到动作，手里有物品时显示该物品。没有独立手臂的实体会出现一对魔法手掌。冷却 0.5 秒，不耗魔力，不造成伤害，不限制移动或操作。[离线动作预览](docs/images/67-staff.gif) |
| **传送石**          | 右键打开传送列表（与传送锚点共用 GUI），传送消耗经验/耐久                    |
| **原石 / 甜甜花酿鸡** | 原石（`primogem`）收录于「材料」，甜甜花酿鸡（`sweet_madame`）收录于「食物」 |
| **《云·原神》音乐唱片** | Epic 稀有度，47 秒宣传曲，基于 MC 26.2 `JUKEBOX_PLAYABLE` 数据组件 + `JukeboxSong` datapack 注册表实现 |
| **Meme 画作（×12）** | 12 张自定义画作（`meme_01`–`meme_12`），Uncommon 稀有度，收录于「悠哉世界 → 画作」分组 |

### 6. 自定义方块

| 方块                    | 特性                                                           |
| ----------------------- | -------------------------------------------------------------- |
| **悠哉矿 / 深层悠哉矿** | 主世界生成，掉落经验 2–5，需钻石镐                             |
| **烈焰矿** | 只在新生成的下界区块中替换下界岩。用钻石级或更高级的镐采集矿石，放入熔炉或高炉可炼成烈焰锭。带有熔炼附魔的镐可直接获得锭。 |
| **陨石** | 主世界每隔 40～100 个游戏日坠落一颗。用钻石级或更高级的镐采集，每块在高炉炼成 1 个陨石锭。 |
| **避陨针** | 放置后立即防止水平半径 300 格内的自然陨石坠落，无需供电或露天放置。用镐可回收，拆除后保护消失。 |
| **悠哉原矿块 / 悠哉块** | 矿物存储方块                                                   |
| **分解台**              | GUI 分解物品为原材料                                           |
| **飞行信标**            | 9.56 方块半径内提供飞行，激活时发光（亮度 12）                 |
| **传送锚点**            | 激活后右键打开传送列表，支持命名/排序/删除/复制坐标（亮度 15） |

**陨石坠落** · 所有玩家共用一份随存档保存的倒计时，睡过的夜晚也计入。到期后，在一名存活且非旁观的玩家周围约 32～96 格内寻找已加载的开阔地表。陨石开始下落前和落地前都会检查床与避陨针，整个落区与它们的水平距离必须超过 300 格。地下和未加载区块中的保护方块同样有效。没有合适地点时会继续等待，成功落地后再抽取下次间隔。

陨石带着火光和烟迹坠地，撞击时不点火、没有爆炸伤害。附近 128 格内的玩家会收到坐标。每颗含 40 块陨石，足够用 35 锭和 9 根木棍做齐全套护甲、剑、镐、斧、锹和锄。护甲的防御值与钻石相同，每件提供 2.5 点韧性和 5% 击退抗性。工具有 1850 点耐久，采掘等级与钻石相同。所有装备都能在铁砧上用陨石锭修理。

**光影材质**：传送锚点、飞行信标、魔力台、悠哉矿物、烈焰矿、烈焰锭及部分法杖和饰品内置 labPBR 贴图，可呈现局部辉光、反光和浅浮雕。Complementary Reimagined 可在光影设置中将 `RP Support` 设为 `labPBR`。支持程度由光影包决定。飞行信标激活后的顶面也使用原版模型光照。

#### 新维度「悠哉世界」

在主世界的平原、森林等地寻找**云渡门遗迹**，靠近并看向门面，蓝绿色旋涡会渐渐显出悠哉世界的景色。左右移动可以看到门框后不同的地形。穿过门面后，落脚点旁会出现回程门，也能从那里望回主世界。也可以使用 **Shift+F → 切换世界 → 悠哉世界**，或右键云渡罗盘。罗盘用指南针居中、四角紫水晶碎片、四边悠哉锭合成。穿越后罗盘留在出发地的背包，返程可空手右键当地建筑中的**归潮石**。门、罗盘与归潮石共用 5 秒冷却。

悠哉世界（`youzaiworldcore:youzai_world`）的阶地与水道上方有天然石拱、环形浮岛和高空碎岛，沿垂云藤可以攀高。维度共有 12 个群系、88 种方块和 36 种建筑，包括 24 座群系建筑、3 处地表遗迹、3 座地牢、3 座地下遗迹、2 艘飞船和 1 座稀有树屋。新地形与建筑在新生成的区块出现。地下只生成稀少的悠哉矿，矿脉起点位于 Y=-48 至 32。默认使用独立的生存池 `youzai_world_pool`，背包、末影箱与经验分开保存。空手起步可用当地材料制作归潮石镐和高炉。

在悠哉世界使用 `/locate biome youzaiworldcore:cloud_sinkholes` 寻找[落云天坑](doc/youzai-caves.png)。坑底可通往萤藤洞庭或霞晶岩窟。沿垂云藤下探，在 Y≈−23 寻找藤泉水庭和霞晶祈殿，再往下到墨岩深渊的 Y≈−46 寻找余烬锻坊。每座遗迹有两只宝箱，[旅行手册](doc/youzai-world.md#落云天坑与地下遗迹)列出了定位指令。

在流云群岛的新区块里，Y=196～236 附近会生成[可以站立的云团](doc/youzai-yunfu.png)。每团含 **3～6 块云浮矿**。沿着云顶的蓝紫色晶体往下挖，用石镐或更好的镐可直接获得**云浮**，无需烧炼。云块徒手可采，用锹更快。

在地表和流云群岛的九个群系中，草地上都能找到[星粟草](doc/youzai-millet.png)。徒手打掉可获得星粟种子，用剪刀则能采下整株。用锄头开垦当地草块或澄壤，右键播种。等穗头全部变成金色再收割，可获得能吃的星粟和下一季的种子。

悠哉世界的新区块里会长出[云蜜桃、青玉梨、日轮橘和暮星李](doc/youzai-fruit.png)。右键采摘树叶下的熟果，拿在手中即可食用。花枝在光照充足时会再次结果，也可用骨粉催熟。树叶有机会掉落对应的树苗。

用星铃花、月光蕨或暮堇兰喂食星铃芽、潮珠螺和云帆鳐，可获得生命恢复、水下呼吸或缓降。入夜后要提防裂面卫、暮棘花与蚀灯魇。洞穴和地牢的暗处白天也会刷怪。

[曦帆货艇、双月巡空舰和栖霞树屋](doc/youzai-sky.png)各有两只战利品箱。两种飞船出现在流云群岛上空，树屋只在翠玉湾、杏霞丘陵和雾松林的平缓陆地上出现，比地牢更稀有。[查看定位指令与登船路线](doc/youzai-world.md#飞船与栖霞树屋)。

六种生物的刷怪蛋都能在创造物品栏的「刷怪蛋」标签页或「悠哉世界」的「刷怪蛋」分组中找到。

[云环地形对照](doc/youzai-terrain.png) · [生物图鉴](doc/youzai-fauna.png) · [遗迹与地牢](doc/youzai-expeditions.png) · [旅行手册与配方](doc/youzai-world.md) · [云渡门遗迹](doc/youzai-gates.png) · [群系地形](doc/youzai-biomes.png) · [山野建筑](doc/youzai-vales.png) · [海天建筑](doc/youzai-heights.png) · [建材与草木](doc/youzai-blocks.png)

#### 三维度装饰小结构

[图鉴与定位方法](doc/README.md)收录 36 种小结构。主世界的林地和平原可以找到风车、篷车和营地，沙漠与恶地有日晷、尖塔和凉棚。下界的岩台上能见到肋骨、风铃与残舟。末地外围岛屿有星轨仪、折纸鹤和棋盘等。它们只随新区块生成，没有专属战利品、刷怪笼或机关。

### 7. 坐姿交互系统

右键点击楼梯（StairBlock）或台阶（SlabBlock）即可坐下，无需命令或特殊物品。

- **触发条件**：主手为空 + 右键楼梯/台阶（无需潜行）
- **实现方式**：创建不可见、无碰撞箱的 `SeatEntity` 作为载具 → 玩家骑乘（`startRiding`）
- **Y 轴定位**：楼梯下半部分/台阶下半部分 → 坐高 +0.5；楼梯上半部分/台阶上半部分/双层台阶 → 坐高 +1.0
- **离开座位**：原版潜行下马机制（`removeVehicle`）
- **实体自毁**：无乘客时自动销毁

### 8. 魔力系统

全新的魔力值系统，为特殊法杖提供能量。

- **最大魔力**：100
- **自动恢复**：每 20 tick（1 秒）恢复 1 点
- **客户端 HUD**：`ManaHudRenderer` 渲染魔力条
- **网络同步**：每 5 tick 通过 `ManaSyncPayload` 向客户端同步
- **消耗途径**：烈焰法杖（10 魔力/次）、天星法杖（60 魔力/次）

### 9. 传送锚点系统

基于方块的玩家自主传送网络，右键交互即可命名、保存和远程传送。

- **方块**：`tp_anchor`，激活后发光（亮度 15），由 `TeleportAnchorBlockEntity` 管理激活者集合
- **激活流程**：右键未激活锚点 → `TeleportAnchorNameScreen` 命名界面（最多 32 字符）→ 粒子效果 + 音效
- **传送流程**：右键已激活锚点 → `TeleportAnchorScreen` 列表（显示维度池标签、维度、坐标）→ 选择目标 → 传送
- **消耗与冷却**：同维度 1 级经验 / 跨维度 2 级经验（创造免费）；3 秒全局冷却
- **维度池隔离**：锚点激活时记录所在维度池（`poolId`），跨池传送进行归属校验
- **编辑功能**：重命名、上移/下移排序、删除、一键复制坐标到剪贴板
- **数据持久化**：基于 `SavedData`，服务端重启不丢失
- **渲染**：`TeleportAnchorBlockEntityRenderer` 通过 `RenderState` + 程序化自定义几何体（`queue.submitCustomGeometry`）绘制逐玩家纹理，无外部模型文件
- **村庄结构注入**：`VillageStructureInjector` 替换 5 种原版村庄（平原/沙漠/热带草原/雪原/针叶林）的 `town_centers` 模板池，注入带传送锚点的自定义集会点结构（基于原版 Jigsaw / 模板池 API）
- **命令支持**：`/yzwc teleport_anchor list [player]` 列出传送点（含可点击传送链接）

### 10. 维度池系统

多世界服务器的独立状态池系统——不同池之间玩家拥有独立的背包、生命、效果和游戏模式。

- **8 个预定义池**：生存世界（含主世界、下界、末地）、悠哉世界、主城、玩法、创造、建筑、指令区、教程世界
- **池配置**：在服务器启动时读取。修改池配置后重启生效。
- **池切换流程**：先写回滚档和源状态，确认到达后应用目标池背包、经验和游戏模式。进程崩溃时，尚未完成的切换在玩家重连后恢复出发状态。
- **菜单和指令落点**：优先使用目标池上次离开的位置，其次是目标池配置的出生点，最后使用池内首个已加载维度的 `(0.5, 100, 0.5)`。悠哉世界在没有记录和配置时会改找原点附近的安全地表。首次进入采用独立的初始状态。
- **个人重生点**：每位玩家在每个池内保存一个重生点。床、重生锚和 `/spawnpoint` 按重生点所在维度归档。升级时，原有的个人重生点归入其所在池。
- **玩家额外状态**包括按池保存的 `/tag` 标签、附魔随机种子和最近一次死亡位置。魔力按池计算和恢复，服务器进程重启后各池从满值开始。
- **原版计分板**的目标、目标分数、队伍和显示槽按池隔离。旧计分板归主世界所在的池。控制台默认以主世界为执行维度，可用 `/execute in <维度> run scoreboard …` 或 `/execute in <维度> run team …` 管理其他池。
- **故障恢复**会拒绝载入不完整的目标玩家档或损坏的目标池计分板，保留原文件。切换途中失败会回滚。维度池备份包括玩家档和计分板。
- **死亡重生**：非生存池优先使用该池内有效的个人重生点，其次使用该池配置的出生点。两者都不可用时恢复生存池上次保存的维度、位置、背包和游戏模式，回生存池的过程不消耗守护之心、图腾或重生锚充能。
- **跨池传送**：支持维度传送门、命令传送、复活事件等多种触发
- **数据存储**：池配置在 `yzwc/server/config/global_settings.json` 的 `dimensional_inventories_module.pools`，玩家状态 `<world_name>/data/yzwc/data/dimensional_inventories_module/<pool-id>/<uuid>.json`

### 10.1 动态维度管理

- `/yzwc md` 支持运行时创建、命名、绑定、重置、删除和跨存档导入维度，只管理本功能创建或导入的维度。
- 内置主世界、下界、末地、超平坦、虚空、白色玻璃和水世界模板，可扩展原版维度 JSON 模板，种子遵循原版规则。
- 下界／末地只允许一层绑定，不改变维度池归属。下界坐标比例为 8:1，末地返回父维度有效重生点；返回门贴合地形，本期无末影龙战斗。
- 安装暮色森林后，可用 `/yzwc md set <子维度ID> as_twilight_forest <父维度ID>` 设置第三种绑定。Mixin 接入原生水池激活与双向传送，沿用暮色权限和目标建门规则；关系可重启恢复，解绑和在线限制统一生效。见 [暮色森林传送门支持](docs/TWILIGHT_PORTALS.md)。
- 除显示名称外，修改操作遇到相关维度内的在线玩家时拒绝执行。删除前必须手动解绑。
- 导入指令为 `/yzwc md import <存档目录名称> <源维度ID> <目标维度ID> [importEntity]`，源存档放在 `import_saves/`，默认不导入实体，始终保留源存档；只导入指定维度，不导入绑定关系和子维度。
- 配置随全局备份，区块和实体不备份。命令、模板、存储及隔离服务端验证见 [动态维度管理](docs/DIMENSION_MANAGEMENT.md)。

### 11. 隐身系统

创造模式下的管理员巡查隐身，通过服务端可见性和实体追踪隐藏其他玩家可见的信息。

- **命令**：`/yzwc function invisibility [true|false]`（省略参数查询；需 OP 4 或对应权限，LuckPerms 显式拒绝优先；客户端经 `InvisibilityPayload` 转发）
- **生命周期**：开启时伪装退服、移除 Tab 并解除其他玩家的实体追踪，本人显示白色 Boss 栏。显形先恢复玩家信息，再通过原版追踪器恢复完整实体同步；断线不重复广播退出。状态不保存，也不添加药水效果
- **持续过滤**：覆盖新玩家加入、换维度与重新接近、玩家信息更新和 Bundle、服务器列表人数及抽样名单、Tab／侧边栏人数、`/list`、玩家补全和选择器、地图位置共享、AFK 与成就自动广播，以及音乐候选名单
- **交互与被动痕迹**：隐身者不改变箱子／木桶／末影箱／潜影盒的公开开启人数，动画和声音只发给本人；粒子和陶罐按实际调用者处理。不自动拾取、不推动其他实体、不触发压力板／绊线或幽匿振动，不作为普通生物的可见敌对目标，也不单独激活自然刷怪范围或计入睡眠人数
- **自动关闭**：每 10 tick 检查创造模式及权限；本人主动关闭不受模式或权限变化限制。旧版残留的特征匹配无限隐身效果可通过 `false` 清理，普通药水效果保留
- **保证范围**：普通玩家的常见渠道被屏蔽；主动聊天、改变方块、攻击、丢物和交互命令仍可暴露。连接、区块加载、日志及其他模组／代理／API 的数据仍真实存在，不能保证与真正离线完全等价。实现范围、离线验证和联机验收见 [隐身说明](docs/INVISIBILITY.md)

### 12. 冒险等级与属性系统

基于玩家行为的经验等级系统，并提供可分配的属性成长，二者共享同一成长框架。

- **冒险等级（经验）**
  - **经验获取途径**：挖掘 50 方块（+25）、放置 50 方块（+25）、死亡（+10）、守护之心保护（+50）、不死图腾触发（+500）、完成进度（+50）
  - **升级公式**：`C = 200 + 20 × log₁₀(2n)²⁰`（n 为当前等级，n ≥ 1；低等级 n≤5 时 C≈200–220，之后随 log₁₀(2n)²⁰ 幂律快速增长，n=10 约 4000，高等级触及 Int 上限）
  - **网络同步**：`LevelExpSyncPayload`（S→C）同步经验值
- **属性系统**
  - 每提升 10 级获得 1 个属性点；属性点可用于提升 8 项属性：最大生命值（每点 +1 生命上限）、恢复速度（每点 +1%）、挖掘速度（每点 +1%）、移动速度（每点 +1%）、幸运（每点 +1）、跳跃高度（每点 +1%）、氧气消耗速度（每点 -1%）、饱食度消耗速度（每点 -1%）
  - 每项属性最多提升 20 次，可在 `/yzwc` 冒险等级菜单中加点或降点；降点返还 1 个属性点
  - 经验值、等级与属性点上限均为 unsigned int 最大值（4294967295），超出自动钳制到上限
  - **管理指令**（需 OP 4 或 `youzaiworldcore.command.levelmgr`）：`/yzwc levelmgr add exp|level|point <value> [player]`、`/yzwc levelmgr set exp|level|point <value> [player]`、`/yzwc levelmgr reset [player]`
  - **客户端 HUD**：`AdventureLevelHudRenderer` 渲染等级与属性
  - **网络同步**：`AttributeSyncPayload`（S→C）同步属性数据；`AttributeUpgradePayload`（C→S）请求加点或降点
  - **存储**：`yzwc/server/data/skill_module/data.json` 的 `levels` 与 `attributes` 两块（按玩家 UUID 持久化）
  - **离线验证**：`python3 -B tools/verify_level_manager.py`（等级公式、经验累加、每 10 级属性点与 unsigned int 上限）

### 13. 占位符系统

集成 Placeholder API，注册 `%luckperms_*%` 命名空间，提供 **32 个占位符**（11 个静态 + 21 个动态参数型）：`prefix`、`suffix`、`meta`、`meta_all`、`prefix_element`、`suffix_element`、`context`、`groups`、`inherited_groups`、`primary_group_name`、`has_permission`、`inherits_permission`、`check_permission`、`in_group`、`inherits_group`、`on_track`、`has_groups_on_track`、`highest_group_by_weight`、`lowest_group_by_weight`、`highest_inherited_group_by_weight`、`lowest_inherited_group_by_weight`、`highest_group_weight`、`current_group_on_track`、`next_group_on_track`、`previous_group_on_track`、`first_group_on_tracks`、`last_group_on_tracks`、`expiry_time`、`inherited_expiry_time`、`group_expiry_time`、`inherited_group_expiry_time` 等。

### 14. 权限系统

模组通过 LuckPerms 提供细粒度权限控制。使用 `LuckPermsHelper.checkPermission` 的功能优先采用 LuckPerms 的允许或拒绝结果，节点未设置或 LuckPerms 不可用时按功能的原版默认权限处理。

**游戏内权限管理**位于 **Shift+F → 更多 → 管理 → 玩家与世界 → 权限管理**。服务端需安装 LuckPerms，客户端和服务端需更新到支持此页面的版本。入口和每次操作均要求通过服务器登录检查并拥有原版 4 级 OP。

1. 点击在线玩家，或使用已被 LuckPerms 记录的离线玩家完整名称或 UUID 查找。
2. 选「添加权限」后，可在「命令目录」里展开分类，按操作说明选择常用 Core 命令节点，也可以手动输入其他模组的节点。选「允许」或「拒绝」，再选择永久、1 小时、1 天、7 天或 30 天并保存。
3. 点击列表中的权限可修改允许／拒绝和到期时间，或确认移除。新增权限为全局范围，编辑已有条目会保留其上下文。
4. 用「检查生效权限」查看指定节点的 LuckPerms 结果，包括从组继承的权限及匹配节点。在线查询按玩家当前环境计算，离线查询按服务器静态环境计算。

### 15. 创造模式标签页

本模组的物品统一收录于 **「悠哉世界」一个创造标签页**（`youzaiworldcore:youzai_world`），内部按用途分为九组。

| 分组 | 内容 |
| --- | --- |
| 方块 | 悠哉矿物、烈焰矿、陨石、功能方块、红石装置、大字牌、归潮石、云浮系列方块、地表与建筑方块、植被及星粟种子 |
| 工具与武器 | 5 件悠哉工具、9 件陨石装备、5 把法杖 |
| 材料 | 悠哉原矿、悠哉锭、悠哉粒、烈焰锭、云浮、陨石锭、原石 |
| 食物 | 四种鲜果、星粟、甜甜花酿鸡 |
| 实用物品 | 守护之心、隐形展示框、云渡罗盘、传送石、传送/返回卷轴、墨囊、音乐唱片 |
| 刷怪蛋 | 三种精灵和三种夜行生物的刷怪蛋 |
| 画作 | 12 张自定义 Meme 画作（meme_01–meme_12） |
| 工具包 | 9 个预设潜影盒，保留名称、颜色和完整内容 |
| 附魔书 | 遍历 `ModEnchantments.ALL`，保留每种附魔的全部等级 |

九类分组从标签页的物品清单自动生成，已有客户端配置无需重置。为 `youzaiworldcore:youzai_world` 新增的自定义规则优先生效，剩余物品再按内置分类分组；关闭分组后，全部物品仍在这一个标签页中平铺显示。

#### 创造物品分组

参考 Inventory Item Groups 实现可折叠分组，同时支持原版和 YZUI 创造物品栏。默认提供 **103 条可编辑原版规则**，另有上述 **9 个悠哉世界内置分类**及 **4 条精妙背包兼容规则**。点击带 `+` / `−` 的组头展开或收起，也可悬停后按回车或空格操作；展开后点击具体物品取用。

Minecraft **26.3** 的 16 色坐垫在「染色方块」中合并为「坐垫」分组；已有配置也会应用该补充分组，自定义规则优先。新增羊毛和混凝土楼梯、台阶分别并入羊毛、混凝土组，白杨木系列及架子蘑菇沿用现有对应分类。默认地面覆盖物规则同时包含红色灌木，已有规则可添加 `_shrub` 或恢复默认后保存。

精妙背包（Sophisticated Backpacks）的 `sophisticatedbackpacks:main` 分栏按 **背包、升级背包、堆叠升级、堆叠升级转换** 分组。普通背包保留各染色变体，堆叠升级排除 `_conversion`，转换类单独匹配；已有配置无需重置，自定义规则优先。

Fabric 26.3 移植版 **3.24.1.0** 的 `stack_downgrade_tier_1/2/3` 也归入转换组；其标签页和六种背包 ID 保持兼容。

展开与收起带约 **200 毫秒**的缩放和轻微位移过渡，组头略微放大、加减标记旋转切换；连续点击可从当前进度反向播放。收起中的成员只用于展示，动画结束后再移除并更新滚动范围。

在 **YouzaiWorldCore 设置 → 界面外观 → 创造物品分组** 中可启用或停用、切换原序 / 物品 ID 排序、开启每秒轮播预览，以及新增、编辑、删除、调整规则优先级。规则支持标签页 ID、精确物品 ID、包含片段和排除片段。配置写入 `yzwc/client/global_settings.json` 的 `inventory_item_groups_module`；仅影响本机显示，保留药水、附魔书等全部组件变体，搜索、快捷栏预设和真实背包不折叠。详见 [功能分析与配置说明](docs/创造物品分组.md)。

### 16. 预设物品系统

创造模式「悠哉世界 → 工具包」分组中的九大预设潜影盒（`PresetItems.createPreset01`–`createPreset09`）：

| 预设       | 颜色   | 内容                                      |
| ---------- | ------ | ----------------------------------------- |
| 毕业套装   | 红色   | 满配下界合金装备、全附魔工具/武器、消耗品 |
| 毕业套补充 | 橙色   | 实用工具、建筑材料、额外防具              |
| 不死图腾   | 黄色   | 27 个不死图腾                             |
| 炸药包     | 灰色   | 27 组 × 64 TNT                            |
| 烟花火箭   | 粉红色 | 27 组烟花火箭                             |
| 重锤套装   | 淡蓝色 | 3 把不同附魔配置的重锤（Mace）            |
| 附魔之瓶   | 黄绿色 | 27 组 × 64 附魔之瓶                       |
| 末影珍珠   | 绿色   | 27 组 × 64 末影珍珠                       |
| 七彩箭矢   | 淡灰色 | 普通箭 / 光灵箭 / 各类药水箭组合          |

### 17. 成就系统

两大进度分支，共 **31 个**成就（`data/youzaiworldcore/advancement/`）：

- **悠哉世界**（`youzaiworld/`，21 个）：获取悠哉系列材料（`have_raw_yz` / `have_yz_ore` / `have_yz_ingot` / `have_yz_block`）、制作工具（`have_yz_series_tool` / `have_yz_series_all_tools`）、使用分解台 / 飞行信标 / 守护之心 / 凭虚法杖（`used_*` / `have_*`）、发现传送锚点与传送网络（`discover_teleport_anchor` / `teleport_network` / `village_teleport_network`）、探索云原神遗迹与远古遗迹（`discover_cloud_genshin_ruins` / `ancient_ruins`）、完成全部新手教程（`complete_the_tutorials`）
- **趣味小挑战**（`fun_little_challenge/`，10 个）：`cake_is_a_lie`（蛋糕是谎言）、`foodie`（美食家）、`get_emerald_blocks`（绿宝石块）、`like_cows_and_pigs`（像牛和猪）、`max_luck`（最大幸运）、`stuck_in_cobweb`（蜘蛛网）、`tested_stonecutter`（我成了建材——站在切石机上死亡）、`way_home`（回家之路）、`wearing_copper_armor`（铜盔甲）

### 18. 调试与配置

#### 18.1 文件存放布局（服务端）

从本版本起，服务端所有配置 / 数据 / 备份 / 缓存文件统一收拢到游戏根目录下的 `yzwc/server/`，
需要随存档走的内容则放在 `<world_name>/data/yzwc/`。路径一律由 `config/ModPaths` 解析，
模块内不再手写散装路径。

```
<游戏根目录>/yzwc/server/
├── config/
│   ├── global_settings.json                # 全局配置（与世界无关），按功能模块分节
│   └── user_settings/
│       └── <玩家UUID>.json                 # 玩家个人配置（注册时创建，注销时删除）
├── data/
│   └── <模块名>/data.json                  # 各模块数据文件
├── backup/
│   └── <模块名>/*.zip                      # 各模块备份压缩包
└── temp/
    └── <模块名>/                           # 各模块缓存 / 临时文件（每次开服清空）

<存档目录>/data/yzwc/
├── config/ · data/<模块名>/ · backup/<模块名>/ · temp/<模块名>/
```

**JSON 结构约定**：所有配置文件都是「先按功能模块分类，再写该模块的配置项」：

```json
{
  "core_module": {
    "dev_mode_enabled": false,
    "log_level": 0
  },
  "afk_module": {
    "enabled": true,
    "threshold_seconds": 300
  }
}
```

**新开服自动生成**：首次启动（文件不存在）时会直接写出一份**包含全部模块默认值**的完整
`global_settings.json`，以及各模块数据文件，并建好
`config/ data/ backup/ temp/` 四层目录骨架 —— 不需要先跑一遍服务器才知道有哪些配置项。
玩家个人配置文件在账户注册时创建，同样带上全部个人设置的默认值。

**错误处理**：不做配置迁移或容错回退。一旦读到结构 / 类型非法的配置：

1. 把出错文件改名隔离为 `<原文件名>.error`（已存在则追加时间戳，绝不覆盖旧的隔离文件）；
2. 在原路径**重新生成一份默认配置**，给管理员一个正确格式的参照；
3. 控制台打印「文件 / 位置 / 原因 / 隔离到哪 / 已重建哪个」；
4. **直接崩溃退出**，由管理员对照 `.error` 把改动搬回新文件后再启动。

若第 1 步改名失败（文件被占用等），则跳过第 2 步，绝不覆盖现场。

#### 18.2 配置一览

| 配置           | 存放位置                                                                  | 内容                                                                                     |
| -------------- | ------------------------------------------------------------------------- | ---------------------------------------------------------------------------------------- |
| 模组核心       | `yzwc/server/config/global_settings.json` → `core_module`                 | `dev_mode_enabled`、`log_level`（0–3，仅服务端诊断） |
| Api 网桥       | `global_settings.json` → `api_module`                                     | Api 地址（生产环境为 `https://api.mcyzw.top`）、HMAC 共享密钥、请求超时（默认 10 秒）       |
| 账户与认证     | Api 服务端 SQLite `game_accounts` / `game_sessions`                       | 玩家代号、密码哈希、UUID、会话、登录冷却；模组仅保留运行期非凭据缓存                    |
| 自定义外观     | Api 服务端 SQLite `game_cosmetics`                                        | 皮肤和披风二进制数据；Minecraft 服务端不保存 PNG 文件                                   |
| 邮件数据       | Api 服务端 SQLite `game_mails` / `game_mail_refs`                         | 邮件正文（含附件）与每玩家收件箱引用；Minecraft 服务端不再保存邮件文件                  |
| 玩家个人配置   | `yzwc/server/config/user_settings/<UUID>.json`                            | `double_doors_module`、`function_module`（7 个个人功能开关：梯子延展/作物经验/工具信息/方块动画/合成音效/物品闪光/伤害跳字） |
| 客户端外部设置 | `yzwc/client/global_settings.json` → `core_module` | `dev_mode_enabled`、`log_level`（0–3，即时生效）、`yzui_enabled`、`yzui_vanilla_layout`、`oppo_sans_enabled`、调试地址/端口 |
| DebugLogger | `util/DebugLogger` | 两端独立，普通日志始终可见，诊断日志按0–3档累积输出 |
| 更新检查设置   | `global_settings.json` → `update_module`                                  | `enabled`（开关更新检查，UpdateCheckerConfig）                                           |
| 试炼宝库设置   | `global_settings.json` → `trial_vault_module`                             | `enabled`（无限领奖开关，TrialVaultConfig，默认 true）                                   |
| 邮件设置       | `global_settings.json` → `mail_module`                                    | 过期策略、权限节点/等级、附件上限、过期清理与未读刷新间隔                                |
| AFK 设置       | `global_settings.json` → `afk_module`                                     | 检测阈值、前缀/广播/无敌/自动踢出等                                                     |
| 老吴贴贴设置   | `global_settings.json` → `laowu_meme_module`                              | 全局开关、冷却时间等                                                                    |
| 全局事件开关   | `global_settings.json` → `event_module`                                   | 死亡音效 / 唱片机循环 / 幼年僵尸削弱 / 凋零头颅 / 三叉戟虚空保护 / 作物经验              |
| 带电苦力怕     | `global_settings.json` → `charged_creeper_module`                         | `enabled`、`chance`                                                                     |
| 末地传送门     | `global_settings.json` → `end_portal_module`                              | 精准采集要求 / 直接入背包 / 龙蛋提示                                                    |
| 原地重生       | `global_settings.json` → `respawn_module`                                 | 启用的维度池与独立维度列表                                                              |
| 维度池         | `global_settings.json` → `dimensional_inventories_module`                 | `pools` 池定义列表                                                                      |
| 冒险等级/属性  | `yzwc/server/data/skill_module/data.json`                                 | `levels` / `attributes` 两块，按玩家 UUID 持久化                                         |
| 宠物备份       | `<world_name>/data/yzwc/backup/pet_module/backups/daily-YYYY-MM-DD.zip`   | 统一玩家数据备份每天 04:00 生成                                                         |
| 玩家统计数据   | `<world_name>/data/yzwc/data/status_module/data.json` + Api `game_player_stats` | 本地按月重置并保留待上传批次；首次上传完整快照，之后仅上传变化玩家和统计字段；Api 服务端按游戏 UUID 累计保存，不因本地月度重置而清零 |
| 维度池玩家状态 | `<world_name>/data/yzwc/data/dimensional_inventories_module/<池>/<uuid>.json` | 各池内玩家的独立背包与状态                                                          |

日志配置、输出文件及归类规则见[日志系统](docs/LOGGING.md)与[逐文件归档清单](docs/LOGGING_AUDIT.md)。


### 19. 附魔等级语言补丁系统

对 Minecraft 语言文件（含原版、资源包与模组）中**附魔等级**与**药水效力**的渲染进行补丁的能力型系统，让高等级附魔以更直观的形式（如中文数字）展示。

- **API（`EnchantmentLevelLangPatch`）**：`registerPatch` 通用键谓词补丁；`registerEnchantmentPatch` / `registerPotionPatch` 注册附魔等级 / 药水效力专用渲染钩子；`intToRoman` 提供整数到罗马数字转换（1–3998，查表实现）
- **中文数字补丁（`ChineseExchange`）**：将等级数字渲染为简体中文（一二三…）或大写中文（壹贰叁…），配套 `NumResultCacheMap` 缓存与 `ValueTableHolder` 数值表优化性能
- **配置切换**：`EnchantmentLevelLangPatchConfig.setCurrentEnchantmentHooks` / `setCurrentPotionHooks` 选择启用哪个补丁；`IndependentLangPatchRegistry` 以命名空间键（`NamespacedKey`）管理注册项
- **客户端接入**：`EnchantmentLevelLangPatchMixin` 将补丁注入语言加载流程
- **用途**：使中文玩家以「十级」「一百级」等中文数字阅读高等级附魔，避免罗马数字冗长难读

### 20. 拾取显示与伤害跳字系统

客户端即时反馈：拾取物品与经验时显示获得条目，实体受伤时在受击位置显示实际伤害跳字。

- **处理链路**：`AddEntriesHandler` 接收拾取事件并加入队列 → `PendingPickupQueue` 维护待显示条目 → `DrawEntriesHandler` 逐帧绘制
- **条目类型**：`DisplayEntry` 抽象基类，具体实现 `ItemDisplayEntry`（物品，含数量/堆叠信息）、`ExperienceDisplayEntry`（经验值）与 `SubtitleDisplayEntry`（字幕文本 + 方向指示，由 `SubtitleCaptureHandler` 捕获原版字幕事件后与拾取提示共享渲染区域）
- **客户端接入**：`PickUpNotifyMixin` 拦截拾取通知驱动显示；`ClientNetworking` 处理客户端网络相关逻辑
- **伤害跳字**：`DamageNumberLivingEntityMixin` 比较 `LivingEntity#hurtServer` 前后的生命值与吸收生命值，得到护甲、附魔、抗性和护盾结算后的实际损失；服务端经 `DamageNumberPayload`（S→C）同步受击位置，客户端 `DamageNumberRenderer` 使用 26.2 提交式世界渲染管线绘制上浮、横移并淡出的红色数字
- **个人开关**：`/yzwc function damage_numbers [true|false]` 控制自己是否接收伤害跳字，省略参数时查询；新玩家默认开启，状态按 UUID 持久化至 `yzwc/server/config/user_settings/<UUID>.json` 的 `function_module` 分节
- **可见性与性能**：仅向已开启且正在追踪目标的玩家同步；隐身目标不会向无关旁观者暴露位置。客户端最多保留 256 条跳字，并只渲染 64 格内的数字

### 21. 世界增强功能

一组原生集成、不依赖外部库的"世界微调"增强（灵感来自社区经典玩法），覆盖生物行为、掉落归集、末地机制、试炼密室与农业自动化：

- **天然带电苦力怕（Naturally Charged Creepers）**：苦力怕进入服务端世界时，以可配置概率（`chance`，默认 0.1 / 10%）标记为带电状态。通过 Mixin 暴露的 `DATA_IS_POWERED` 实体数据写入，确保客户端闪电光环正确同步；数据标签去重避免区块重载重复判定。配置在 `global_settings.json` 的 `charged_creeper_module` 分节（`enabled` 默认 true、`chance` 默认 0.1，超出 [0,1] 直接报错退出）。命令：`/yzwc event naturally_charged_creepers enable [true|false]` / `settings chance [double]`
- **紫颂果就近掉落（Chorus Fruit Drops Nearby）**：破坏紫颂植物后，其掉落的紫颂果会被就近传送至最近被破坏的紫颂植物位置（水平距离 < 20 格、2 秒时间窗内），避免果实散落满地
- **末影龙鞘翅掉落（Dragon Drops Elytra）**：末影龙被击杀时额外掉落一个鞘翅并广播提示；击杀归属优先级：直接玩家 → 弹射物发射者（弓/弩/三叉戟）→ 30 格半径内最近玩家
- **末地传送门增强**：① 末地传送门框可被精准采集镐破坏并掉落（含已嵌末影之眼），同时清除激活的传送门方块；② 末影龙被击杀时向附近玩家额外给予一个龙蛋；③ 新增合成配方 `craftable_end_portal`（末影之眼 + 龙蛋 + 末地石 → 12 个末地传送门框）。配置在 `global_settings.json` 的 `end_portal_module` 分节，三项开关（精准采集要求 / 直接入背包 / 龙蛋提示）
- **监守者战利品（Warden Loot）**：玩家击杀监守者时直接发放 300 经验，并掉落 bundle 战利品（含尖啸催生体、下界合金碎片/钻石/金锭等随机池、远古城市风格物品、附魔书——50% 迅捷潜行 I–III / 50% 灵魂疾行 I–III，受抢夺附魔加成）。由 `WardenDeathHandler`（`ServerLivingEntityEvents.AFTER_DEATH`）实现，取代脆弱的数据包 tick 扫描
- **切石机伤害（Stonecutter Damage）**：站在切石机方块上会受到持续伤害——首次站上立即造成 1 颗心伤害，之后每 1.5 秒（30 tick）一次，直至离开；死亡显示自定义消息"尝试用身体测试切石机的锋利度"，并授予「我成了建材」成就。创造/旁观模式免疫。由 `StonecutterDamageHandler`（分时扫描 + 独立计时器，性能优先）实现
- **试炼宝库无限领奖（Trial Vault）★新增**：移除试炼宝库「每玩家仅可领奖一次」的限制，同一玩家可对同一宝库反复插钥匙领奖。由 `VaultServerDataMixin` 精确注入 `VaultServerData#hasRewardedPlayer`（恒返回 false）与 `#addToRewardedPlayers`（取消写入）实现，而非通配 Redirect。配置在 `global_settings.json` 的 `trial_vault_module` 分节（`enabled` 默认 true）。命令：`/yzwc event trial_vault enable [true|false]`。参考 trial-chamber-time-removal 设计思路，原生重写、无前置依赖
- **骨粉催熟甘蔗（Bone Meal Sugar Cane）★新增**：手持骨粉右键甘蔗可将其催熟一格（上限 3 格高）；同时注册**发射器行为**（`BoneMealSugarCaneDispenserBehavior`），发射器装骨粉亦可催熟正对的甘蔗，便于自动化农场
- **混凝土粉末遇水固化（Concrete Powder Solidify）★新增**：混凝土粉末以**掉落物实体**形式落入水中时自动固化为对应颜色的混凝土物品实体（原版仅方块形态固化）。`ConcretePowderSolidifyHandler` 每 20 tick（1 秒）扫描一次以控制性能，颜色映射表在初始化时由注册表构建
- **幼年僵尸削弱（Baby Zombie Weakening）★新增**：降低幼年僵尸的生成速度与最大生命值，`ZombieFinalizeSpawnMixin` 在实体生成时削减属性
- **唱片机循环（Jukebox Loop）★新增**：唱片机播放完毕后自动循环当前唱片，而非弹出唱片。`JukeboxLoopMixin` 在 `JukeboxBlockEntity` tick 中注入循环逻辑
- **合成音效（Craft Sound）★新增**：从合成结果槽取出成品时播放对应物品的合成音效，替代原版静默取出。`ResultSlotOnTakeMixin` 在物品被取走时注入音效
- **Meme 画作掉落（Painting Drop）★新增**：破坏本模组自定义 Meme 画作时掉落对应的画作物品（原版画作破坏后不掉落物品）。`MemePaintingDropMixin` 在画作实体被破坏时注入掉落逻辑
- **跳过实验性警告（Experimental Warning Skip）★新增**：创建世界时自动跳过"实验性玩法"警告弹窗，提升开发/测试效率。`ExperimentalWarningSkipMixin` 拦截对应屏幕
- **铁锭修复铁砧（Anvil Repair）★新增**：潜行手持铁锭右键铁砧，消耗 1 个铁锭将铁砧按「严重破损 → 损坏 → 正常」逐级修复，保持朝向。由 `AnvilRepairHandler`（`UseBlockCallback`）实现
- **死亡音效（Death Sound）★新增**：玩家死亡时在原版音效之外叠加播放随机全局音效，从 10 种变体（玩家死亡 / 通用死亡 / 末影龙死亡 / 雷声 / 钟声 / 监守者死亡 / 传送门等）中随机。由 `DeathSoundHandler`（`ServerLivingEntityEvents.AFTER_DEATH`）实现，可在 `event_module` 中开关

### 22. AFK 挂机检测系统

服务端每 20 tick 检查玩家活动，默认无操作 300 秒进入 AFK。状态只在本次连接中保存，掉线即清理。

- **检测模式**：`BOTH` 默认优先采用客户端输入，超过 100 tick 没有心跳时回退位置/视角采样；`SERVER` 只用服务端采样；`CLIENT` 无心跳时不自动判定。聊天与命令在所有模式中都算活动。
- **一致的恢复规则**：进入与退出使用同一检测通道。客户端通道有效时，流水、矿车等被动移动不会反复触发挂机/返回；无客户端通道时，服务端仍无法区分主动与被动移动。
- **输入判定**：只记录新的按键按下、鼠标点击/滚轮和世界内实际鼠标移动；长按重复、按键释放、界面内悬停、聊天框未发送的文字及鼠标重新捕获不算活动。打开物品栏/聊天框、截图、切换视角按当前键位绑定排除。
- **手动切换**：`/yzwc afk` 发送前先同步输入序号，切换后旧心跳和回车释放不会立即取消 AFK。新的有效操作仍可恢复，无固定等待期。退出后重新开始完整的空闲计时。
- **显示**：`prefix` 为 Tab 与头顶共用文本（默认 `"[AFK] "`，最多 64 字符，不允许换行）；`tab_prefix_enabled` 和 `nametag_prefix_enabled` 分别控制两处显示，均默认开启。状态变化、加入服务器和配置重载时同步。
- **无敌**：`invulnerable_enabled` 默认关闭。开启后直接拦截 AFK 玩家的伤害（包括饥饿、虚空与 `/kill` 的伤害），不添加、删除或覆盖原有抗性药水；退出或关闭配置后立即失效。
- **踢出与广播**：`broadcast_enabled` 默认开启；`auto_kick_seconds` 默认 0（关闭），从**进入 AFK**开始计时。例如阈值 300 秒、踢出 900 秒，正常 20 TPS 下约在最后活动后 20 分钟踢出。正数须不小于检测阈值；低 TPS 时按服务端 tick 延长实际等待时间。
- **命令**（服务端）：
  - `/yzwc afk` —— 手动切换自身 AFK，默认所有人可用。
  - `/yzwc afk status` —— 查询自身；`status <player>` 和 `list` 需要管理权限。
  - `/yzwc afk settings <key> <value>` —— 管理员运行时修改并保存；`/yzwc reload` 同样会重载 AFK 配置并同步在线状态。
- **配置**：`yzwc/server/config/global_settings.json` → `afk_module`，字段包含 `enabled`、`detect_mode`、`threshold_seconds`、`tab_prefix_enabled`、`nametag_prefix_enabled`、`prefix`、`broadcast_enabled`、`invulnerable_enabled`、`auto_kick_seconds`、`manual_toggle_enabled`。命令接受这些完整键名，也保留 `threshold`、`tab_prefix`、`nametag_prefix`、`broadcast`、`invulnerable`、`auto_kick`、`manual_toggle` 简写。`prefix` 命令的剩余文本按原样保存，不额外添加引号。
- **更新与检测边界**：两端应同时更新，以使用带输入序号的 `afk_heartbeat_v2` 和带名字牌前缀的 `afk_state_v2`；发送前会检查对端通道支持。客户端活动仍属于自报信号，本功能不提供反作弊保证。
- **回归检查**：`python3 tools/verify_afk.py --java-home <JDK25路径>` 在临时目录执行状态机、配置及输入过滤检查；联机验证步骤见 [AFK 验证说明](docs/AFK.md)。

### 23. 传送卷轴系统 ★新增

一次性消耗品，右键蓄力 5 秒后打开传送列表（与传送锚点共用 GUI），传送成功后整张销毁。

- **物品**：`warp_scroll`（传送卷轴）、`return_scroll`（返回卷轴），`stacksTo(16)`
- **蓄力中断**：蓄力期间受到伤害中断，由 `TeleportStoneChargeHandler` 统一处理
- **传送卷轴（Warp Scroll）**：右键蓄力 5 秒 → 打开传送列表（与传送石共用 GUI）→ 选择目标传送 → 消耗 1 张 + 120 秒物品冷却，免 XP/耐久
- **返回卷轴（Return Scroll）**：右键蓄力 5 秒 → 自动寻找当前维度最近已激活锚点并传送 → 消耗 1 张 + 60 秒冷却；无可用锚点时动作栏提示但不消耗
- **冷却机制**：通过 `ServerPlayerGameModeCooldownMixin` 实现物品级冷却，与末影珍珠共用冷却框架

### 24. 魔力台 ★新增

装饰性方块（`magic_table`），作为服务器大厅/功能区的视觉点缀。

- **外观**：四面自定义贴图，自发光 2 级（`RenderShape.MODEL`）
- **属性**：硬度 5.0，爆炸抗性 1200（对齐原版附魔台），需用镐挖掘
- **用途**：纯装饰，无可交互 GUI；收录于创造标签页的「悠哉世界 → 方块」分组

### 25. 老吴贴贴彩蛋系统 ★新增

服务器娱乐彩蛋——两只猫在特定条件下触发贴贴动画、音效与全服粒子特效。

- **触发条件**：两只已驯服的猫（其中一只精确命名为「老吴」）在 6 格内，且有随机冷却（默认 180 秒，可配置）
- **效果**：Geo 骨骼动画、三首内置音效（`laowu2.ogg` / `qiliang.ogg` / `zhanhou.ogg`）随机播放、全服粒子广播；右键任一只可提前释放配对（恢复 AI + 进入冷却）
- **实现**：`LaowuMemeHandler` 每 10 tick 扫描 + 客户端 Geo 模型渲染；服务端选曲确保全体玩家同听（避免各播各的）
- **命令**：`/yzwc event laowu enable [true|false]` / `settings cd [seconds]`（全局开关与冷却）
- **配置**：`yzwc/server/config/global_settings.json` → `laowu_meme_module`（`LaowuMemeConfig`）；客户端音频启用状态存于 `yzwc/client/global_settings.json` → `laowu_meme_module.disabled_sounds`

### 26. 双开门系统

仅支持「同材质木门 / 栅栏门」点击双开的精简实现，按玩家独立开关。

- **触发方式**：徒手右键门 / 栅栏门，`DoorBlockMixin` / `FenceGateBlockMixin` 在 `useWithoutItem` 完成原版开关后调用 `DoubleDoorsHandler.onDoorClick`；潜行时禁用双开，仅保留原版单开
- **配对规则**：在 3×3 水平范围内搜索相邻、同类型（同为 `DoorBlock` 或同为 `FenceGateBlock`）、显示名（材质）相同的配对门，统一同步为被点击门的开合状态；不做递归（仅相邻双开）
- **支持范围**：木门（含双层）、栅栏门（自动对齐朝向）；铁门等无法徒手开启的方块、活板门、红石触发、村民 AI、连锁开门均不在范围内
- **玩家独立开关**：`/yzwc function double_doors [true|false]`（**客户端命令**）控制自身，缺省（不带参数）查询自身状态，新玩家默认开启
- **数据持久化**：`yzwc/server/config/user_settings/<UUID>.json` 的 `double_doors_module` 分节，仅保存被指令显式设置过的玩家（`DoubleDoorsState`，未设置者回退默认启用）
- **客户端转发架构**：`/yzwc` 根命令已在客户端注册（用于 `/yzwc settings` 及转发型子命令），故双开门、隐身等命令在客户端仅做解析与转发，权威状态由服务端通过 `DoubleDoorsTogglePayload` / `InvisibilityPayload`（C→S）承载

### 27. 宠物系统

宠物系统在原版驯服成功后登记动物。猫、鹦鹉、马、驴、骡、羊驼、鹦鹉螺和可驯服的变种都可以在宠物页查看、改名和高亮。登记时保留已有名称的前 32 个字符。登记后请通过宠物栏或宠物命令改名。

- **核心数据结构**：`PetEntry` 记录内部名称（`internalName`）、显示名、行为模式、主人 UUID、信任玩家集合、驯服时间、实体 UUID；全局注册表 `PetGlobalState` 持久化所有宠物
- **狼的行为模式**：`hunting`（狩猎）/ `companionship`（陪伴）/ `attack`（攻击）/ `guard`（守卫）——经 `/yzwc pet set <内部名> mode` 切换
- **其他动物的模式**。静止（`stationary`）以切换时的位置为中心，在周围 5 格内活动。陪伴（`companionship`）沿用原版行为。猫保留原版坐下和跟随。
- **归属管理**。所有宠物都可以用 `trust add/remove/list <玩家>` 管理信任，用 `transfer <新主人>` 转让，也可通过 `release_life true` 确认放生。信任玩家可以查看和高亮。
- 肩载鹦鹉放生或转让时会立即离肩，并在操作时的位置恢复；区块尚未就绪时等待自然加载。转让后归新主人，放生后恢复野生状态。
- **改名和定位**：`rename` 更改宠物名称，`highlight <内部名>` 让已加载的宠物发光 5 秒。
- 主人成功离开维度池时，符合跟随条件的宠物（包括猫）和肩载鹦鹉会在原池暂存。回原池时恢复同一只宠物。静止、坐下或未加载的实体留在原处。鹦鹉螺会等待主人附近有已就绪的水域。
- 宠物注册表由统一玩家数据备份归档。管理员可用 `/yzwc backup list pet_module` 查看备份编号，用 `/yzwc backup restore pet_module [备份编号]` 安排还原。
- **命令架构**：`/yzwc pet` 为**客户端命令**，客户端将参数经 `PetCommandPayload`（C→S）整体转发，服务端 `PetCommand` 持有完整 Brigadier 命令树与权限校验

### 28. 物品高亮系统

纯客户端功能，为手持或指定物品提供描边高亮，便于在背包 / 世界中快速定位目标物品（不影响服务端逻辑）。

- **控制方式**
  - **键位**：`F10` 切换高亮（`key.youzaiworldcore.highlight.toggle`），切换比较模式默认未绑定（`key.youzaiworldcore.highlight.comparator`）；两个按键在原版「控制 → 按键绑定」的「悠哉物品高亮」分类中修改、重置和保存。地图的 11 个按键也在原版「悠哉地图」分类中管理。默认值调整不会覆盖玩家已保存的键位。
  - **命令**：`/yzwc settings highlight_item`
    - `toggle` —— 开/关高亮
    - `color <名称 | custom r g b a>` —— 预设颜色或自定义 RGBA（r/g/b 0–255，a 0.0–1.0）
    - `mode <比较器>` —— 选择触发高亮的物品匹配规则
  - **设置界面**：客户端设置中提供「启用高亮 / 比较模式 / 提示偏好」选项
- **比较模式（Comparators）**：`item_only`（仅物品）、`item_and_amount`（物品+数量）、`item_and_nbt`（物品+NBT）、`item_and_nbt_and_amount`（物品+NBT+数量）、`name_only`（仅名称）、`name_and_amount`（名称+数量）、`namespace`（命名空间）
- **提示偏好（Notification）**：`none`（默认）/ `toast`（吐司）/ `chat`（聊天）/ `overlay`（覆盖层）
- **实现**：`highlightitem` 包（`HighlightItemClient` / `HighLightCommands` / `Configurator` / `Colors` / `ItemComparator`），通过客户端 Mixin 在渲染层注入描边；键位与命令即时生效

### 29. 统计系统（Status）

读取原版统计系统（`Stats`）的玩家行为数据，持久化保存并定期上传到 Api 服务端。

- **入口**：`status/StatsManager`；本地最新副本位于 `<world_name>/data/yzwc/data/status_module/data.json`，损坏文件备份到 `<world_name>/data/yzwc/backup/status_module/`。每月首次 tick 自动重置原版 `stats` 文件、在线玩家统计和模组缓存；重置前快照以批次形式落盘并上传，Api 端通过批次编号幂等地累加到云端总量。平时每 6 小时仅增量上传变化字段；按游戏 UUID 与 `game_accounts` 绑定。后台页面可通过 MCSM 触发一次立即上传。
- **指标**：共 **77 项**，涵盖在线与世界时间、距死亡/休息时间、潜行、跳跃/死亡/击杀、造成/承受/盾牌格挡/吸收/抵抗伤害、步行/潜行/疾跑/水面与水下行走/攀爬/飞行/游泳/鞘翅/矿车/船/猪/快乐恶魂/马/炽足兽/鹦鹉螺/坠落距离、钓鱼、村民交谈与交易、丢弃、睡觉、附魔、炼药锅、盔甲/旗帜/潜影盒清洗、酿造台/信标/工作站与容器交互、音符盒与唱片、袭击触发与胜利、靶子命中、繁殖、敲钟、吃蛋糕，以及原版红石相关物品使用量汇总
- **命令**（服务端）：
  - `/yzwc status <player> list` —— 查看该玩家各项统计（权限 `youzaiworldcore.command.status.query`）
  - `/yzwc status upload` —— 触发一次统计上传（仅服务器后台终端可执行，供 MCSM 使用）
- **权限**：`status.query`（默认 OP 4）

### 30. 邮件系统（Mailbox）

单向的**管理员 → 玩家**服务器信箱 / 公告箱（非玩家间私聊），由管理员经 GUI 发布，玩家在信箱（Shift+F → 邮件）中查收、领取奖励。

- **数据由 Api 服务端权威保存**：邮件正文与每玩家收件箱存在 Api 的 SQLite（`game_mails` / `game_mail_refs`），
  Minecraft 服务端不再保存任何邮件文件。客户端仍走原有数据包，由 Minecraft 服务端在判权限后转调
  `/api/game/mail/*`（HMAC 签名），拉取和发布都以 Api 的数据为准；接收范围解析（需 LuckPerms）与奖励发放留在模组侧。
  所有 Api 调用都是异步的，结果回到服务端主线程后才推送 S2C 数据包。
- **后台也可发布公告 / 通知**：Api 管理页 `/mail`（服内邮件）能查看全部邮件与逐收件人状态，并发布公告与通知
  （奖励邮件、编辑、撤回仍只在游戏内）。发布成功后后台通过 MCSM 向选中的运行中实例发送
  `yzwc mail pull <mailId>`，模组主动拉取单封正文、在线收件人引用与未读数，并用现有 S2C 增量包即时更新客户端。
  `mail_module.unread_refresh_interval_ticks`（默认 3000 tick ≈ 2.5 分钟，0 关闭）保留为面板通知失败或网络抖动时的兜底校准。
- **定位**：发送方仅管理员（OP / LuckPerms `youzaiworldcore.mail` 节点）；接收方二选一——全体成员 / 指定玩家（从账户系统已注册名单中勾选）
- **邮件类型**：公告（ANNOUNCEMENT）、通知（NOTICE）、奖励（REWARD）
- **奖励载体**（REWARD 类型）：物品（最多 10 个槽位，从管理员物品栏复制为模板，不消耗原物）、命令（以控制台执行，支持 `%player%` / `%uuid%` 占位符）、原版经验值、原版等级、本项目冒险经验值、本项目冒险等级（四项可同时选择）
- **过期策略**：可选 1 天 / 7 天 / 30 天（默认）/ 永久；过期未星标自动清理（服务端每次启动时亦会清理「已过期且无任何玩家星标」的邮件），已星标保留文本但禁用领取
- **GUI**
  - **界面适配**　收件箱随菜单宽度切换单双栏。窄屏下按 Esc 或点击返回，先从详情回到列表，再回首页。独立邮件页面按可用空间排版，低于 320×240 GUI 单位时等比缩放。
  - **玩家信箱**　菜单子页和独立信箱共用 `MailInbox`，支持筛选、查看详情、领取、星标和删除。有权限的玩家可打开发信页和已发送列表，返回后保留原收件箱的选择和滚动位置。
  - **发布/编辑页**（`MailComposeScreen`）：接收范围二选一（指定玩家经「选取玩家」弹窗勾选，支持搜索）+ 类型 + 主题 + 正文 + 附件（≤10 物品槽，显示稀有度边框，经「从物品栏选取」按钮挑选）+ 过期下拉；编辑已发送邮件亦复用此界面（`MailSentScreen`[编辑] → 预填 → `MailAdminEditPayload`）
  - **已发送页**（`MailSentScreen`）：已过期邮件不再提供「编辑」「撤回」入口
  - **操作反馈**：领取 / 撤回 / 权限不足等结果在界面顶部以浮动提示条显示（界面未打开时回落到聊天栏）
- **命令**（**客户端命令**，解析后转发；服务端统一鉴权）
  - `/yzwc mail send_mail` —— 打开发布邮件 GUI
  - `/yzwc mail sent` —— 打开已发送邮件管理列表
  - `/yzwc mail recall <mailId>` —— 撤回已发送邮件（Api 删除正文与全部收件箱引用 + 在线推送移除）
  - `/yzwc mail purge [player|all]` —— 清理过期邮件
  - `/yzwc mail list [player]` —— 查看指定玩家信箱
  - `yzwc mail pull <mailId>` —— 服务端控制台拉取后台新邮件（Api 后台通过 MCSM 自动执行）
- **权限**：`youzaiworldcore.mail`（默认 OP 4）；未装 LuckPerms 时以 `mail_permission_level` 回退
- **存储**：邮件正文与每玩家收件箱引用在 Api 服务端 SQLite（`game_mails` / `game_mail_refs`），本地只留设置 `global_settings.json` → `mail_module`；跨世界一致，绑定账户系统（离线账户同样入索引，登录可见）
- **网络**：共 18 个专用数据包（C2S `mail_compose_open` / `mail_open` / `mail_sent_list_request` / `mail_recall` / `mail_purge` / `mail_list_request` / `mail_fetch` / `mail_action` / `mail_admin_send` / `mail_admin_edit` / `mail_player_list_request`；S2C `open_mail_compose` / `mail_list` / `mail_sent_list` / `mail_update` / `mail_op_result` / `mail_unread_count` / `mail_player_list`）

### 31. 自定义附魔

模组注册 **12 个数据驱动附魔**（定义于 `data/youzaiworldcore/enchantment/` JSON，由 `ModEnchantments` 注册 ResourceKey），含 2 个原创附魔与 10 个来自 Raiyon's More Enchantments 的移植附魔（原生重写，无外部依赖）。

#### 原创附魔

- **阳光修复（Sun Repair，`sun_repair`）**：「在阳光下修复工具」。由 `SunRepairHandler` 每 5–10 秒随机间隔检查在线玩家，对处于阳光下（有天空光照、非雨/雷、非夜晚、头顶无遮挡）且带此附魔的损坏物品每 tick 恢复 1 点耐久；覆盖手持、盔甲栏与整个物品栏
- **乐魂涡轮加速器（Spirit Turbo Booster，`spirit_turbo`）**：「附魔在挽具上以提升乐魂移动速度」。由 `HappyGhastTurboHandler` 每 20 tick 检查所有乐魂（Happy Ghast），若其挽具带此附魔，则为其 `FLYING_SPEED` 属性每级追加 +20% 飞行速度

#### 移植附魔（Raiyon's More Enchantments）

| 附魔                   | ID              | 适用物品 | 效果                                                     |
| ---------------------- | --------------- | -------- | -------------------------------------------------------- |
| **生命汲取（Leeching）**   | `leeching`      | 武器     | 击杀目标回复生命值                                       |
| **毒雾（Poison Puff）**   | `poison_puff`   | 三叉戟   | 攻击时释放毒雾效果（`post_attack` → `apply_mob_effect` 中毒 60 秒×级） |
| **火焰弹（Fire Charge）**  | `fire_charge`   | 弩       | 弩射出火焰弹（`projectile_spawned` → `ignite` 100 tick） |
| **音爆弹（Sonic Charge）** | `sonic_charge`  | 弩       | 弩射出监守者音爆（`damage` → `add`，基础 10 +2/级，Java 侧附加后坐力） |
| **懦弱（Cowardice）**      | `cowardice`     | 护腿     | 满血时提升移动速度（Java 侧实现）                       |
| **风弹（Wind Charge）**    | `wind_charge`   | 胸甲/鞘翅 | 鞘翅滑翔时持续加速（Java 侧实现，速度上限 1.5 blocks/tick） |
| **尖刺（Spikes）**         | `spikes`        | 盾牌     | 反弹攻击者伤害（`post_attack` → `damage_entity`，3 伤害/级，40%+30%/级 概率） |
| **弹跳（Bounce）**         | `bounce`        | 盾牌     | 格挡时弹飞攻击者（Java 侧实现）                         |
| **熔炼（Smelting）**       | `smelting`      | 工具     | 挖掘方块时自动熔炼掉落物（Java 侧实现）                  |
| **陨星重击（Meteor Smash）** | `meteor_smash` | 重锤     | 重锤砸地时召唤陨石（Java 侧实现，3 格 AoE 点燃 10 秒）  |

> 以上 10 个移植附魔源自 Raiyon's More Enchantments，本项目参考其设计理念并原生重写，无外部依赖。

### 32. 铁砧使用次数显示

客户端提示增强（`anviluses` 包）。在物品悬浮提示中显示该物品经过铁砧加工的次数与剩余可维修次数：

- **已使用铁砧**：依据 `DataComponents.REPAIR_COST` 反推（`floor(log2(repairCost+1))`）
- **预计剩余可修**：递推模拟原版 `calculateIncreasedRepairCost` 规则，直到下次维修费用达到「过于昂贵」上限（40 级）；为 0 时提示「已无法再被铁砧维修」
- 灵感来自 Anvil Uses（Z1proW），参考 26.2 原版 `AnvilMenu` 反编译实现，独立重写、无外部依赖

### 33. 物品边框系统

客户端视觉增强（`itemborder` 包，参考 ItemBorders 设计理念）。为物品槽位绘制**稀有度渐变色边框**，纯原生 26.2 API（GuiGraphicsExtractor 管线 + `ItemStack.getRarity`），无外部依赖：

- **行为**：基于硬编码常量（总开关、快捷栏绘制、直角、完整四边、辉光增强、稀有度自动着色均默认开启）；普通（白色）稀有度物品默认不绘制
- **预设稀有度分配**：内置约 60 项分配——UNCOMMON（黄）18 项、RARE（青）19 项、EPIC（亮紫）22 项（含悠哉锭/系列工具/守护之心等本模组物品）
- 所有配置为硬编码常量，无可修改配置文件

### 34. Trinkets 饰品槽集成

通过 `data/trinkets/` 数据包为 **Trinkets** 模组声明 4 个自定义饰品槽（Trinkets 为硬依赖），让特定物品可装备至饰品栏而非主物品栏：

| 槽位（slots）    | 物品                              | 说明               |
| ---------------- | --------------------------------- | ------------------ |
| `chest/elytra`   | 鞘翅（Elytra）                    | 胸饰槽装备鞘翅     |
| `chest/backpack` | 背包（Backpack）                  | 胸饰槽装备背包     |
| `offhand/totem`  | 不死图腾（Totem of Undying）      | 副手槽装备不死图腾 |
| `offhand/heart`  | 守护之心（Heart of Guardianship） | 副手槽装备守护之心，物品与槽位均可堆叠 99 个 |

每个槽位含自定义图标与 `trinkets:default` 校验器，order 控制排序。

Trinkets 4.2 的外观槽仅用于展示。守护之心的死亡保护、数量检查和消耗只读取可生效的饰品；隐藏有效槽仍保留效果，消耗后标记库存同步。

**YZUI 饰品交互 ★新增**：YZUI 物品栏（生存 / 创造）不使用 Trinkets 注入的原生槽位，而是实现了一套**悬停指示器**交互——鼠标悬停在可装备槽位上时，在其旁弹出对应饰品槽指示器，点击即可装卸：

- **服务端权威**：所有操作经 C→S 数据包 `trinket_interact`（`TrinketInteractPayload`）提交，服务端通过 Trinkets API 修改权威数据后由 Trinkets 网络层同步回客户端并持久化
- **四种操作**：`ACTION_PLACE`（光标→槽，0）、`ACTION_TAKE`（槽→光标，1）、`ACTION_SWAP`（互换，2）、`ACTION_QUICK_MOVE`（Shift+左键，槽→主物品栏 0–35，3）
- **光标校验**：数据包携带客户端当前鼠标物品（`cursor`）。生存模式只信任服务端 `containerMenu.getCarried()`，创造模式才使用客户端生成的虚拟光标物品；槽位状态、堆叠上限与校验器始终以服务端为准
- **本地预览**：客户端在收到服务端确认前先行本地预览，消除交互延迟感
- **原生槽位屏蔽**：`SurvivalTrinketSlotYzuiMixin` 在 YZUI 屏幕下强制 Trinkets 的 `SurvivalTrinketSlot#isActive()` 返回 `false`，避免其注入槽位在装备位两侧渲染出"无用格子"并与 YZUI 指示器坐标重叠误触；YZUI 关闭时不拦截，Trinkets 原生物品栏行为不受影响（该 Mixin 以 `targets = "eu.pb4.trinkets.impl.slots.SurvivalTrinketSlot"` 字符串声明，适配 Trinkets 4.2.1+26.3 的实现包结构）

精妙背包 Fabric 26.3 **3.24.1.0** 未内置 Trinkets 库存处理器，Core 为其补充可选桥接。**3.24.1.3** 已提供原生联动，Core 保留作者的注册，通过 `SophisticatedBackpackTrinketsMixin` 统一饰品槽读取、缺失附件处理和每玩家槽位列表，再通过 `SophisticatedBackpackTrinketTickMixin` 排除无效槽的升级 tick。饰品背包继续使用背包自身的背负渲染；隐藏只影响显示，有效槽中的背包仍可打开并执行升级。未安装精妙背包时由 Pseudo 跳过，已有原生处理器时不重复注册。

开启 YZUI 后，精妙背包的主界面、嵌套背包、设置与升级 GUI 使用现有容器同款主题。合成结果弹层、颜色选择器、储罐/电池及 GUI 插件保留原尺寸、位置和叠加流程；关闭 YZUI 即恢复原绘制。接入范围、离线核验和游戏内验收见 [精妙背包 YZUI](docs/YZUI_SOPHISTICATED_BACKPACKS.md)。

外观背包覆盖同槽有效背包的显示，包括有效槽为空的情况；功能读取和升级 tick 只作用于可生效槽，隐藏状态同时作用于外观背包。原生饰品界面的外观模式不能通过悬停快捷键误打开同编号的有效背包；B 键读取作者声明的处理器名，新版使用 `trinkets_updated`，旧版补注册使用 `trinkets`。槽位按当前玩家即时读取，不共用作者的跨玩家缓存。

隔离回归：`node tools/verify-backpack-compat.mjs <精妙背包.jar> <JDK25目录>`。新版检查使用作者实际的原生注册、读取和 tick 字节码，先复现原始缺口，再按生产 Mixin 注解接入处理方法验证；测试不启动 Fabric/Mixin 服务，完整游戏内注入和操作仍需实机验收。

### 35. 配置导入/导出

在 YZUI 客户端设置的顶部分页栏选择「导出/导入配置」。基于 26.2 Headless 限制（AWT/文件对话框不可用），采用自动路径 + 备份策略，不依赖外部文件选择器：

- **导出**：将 `config/` 目录（Fabric 与模组通用配置）、`options.txt`（原版游戏设置）、`yzwc/client/global_settings.json`（YouzaiWorldCore 客户端配置）三者打包为 ZIP 并保存到本地（PC 端手动选择路径；Android 端自动存入 `config_backups`，保留最近 5 份）
- **导入**：从 ZIP 还原上述三项配置，要求客户端重启生效（自动备份当前配置至游戏根目录的时间戳备份文件以防失败回滚）
- **入口**：`screen.youzaiworldcore.settings.sidebar_config_io`；`ConfigIOManager` 在客户端启动时自愈检测上次导入中断遗留的孤立 `config_bak_*` / `options_bak_*` / `yzwc_client_bak_*` 备份并恢复
- ⚠️ **范围仅限客户端配置**：服务端配置（`yzwc/server/` 与世界数据目录）不在本功能的打包范围内（本功能面向客户端玩家备份自己的界面/操作设置）

### 36. 更新检查系统（Update Checker）

异步检测模组新版本，提示在线更新或强制更新。

- **入口**：`update/UpdateChecker`（客户端与服务端共用）；运行时从 `https://mcyzw.top/yzwc/version.json` 拉取版本信息，基于 `SemanticVersion` 比较
- **配置**：`global_settings.json` → `update_module`（`UpdateCheckerConfig`，可开关检查）
- **命令**（服务端）：`/yzwc update [check]` —— 触发一次即时检查并反馈结果（普通/强制更新提示 + 可点击下载链接），权限 `youzaiworldcore.command.update`（OP 4）
- **客户端**：`client/update/ClientUpdateState` + `client/screen/ForcedUpdateScreen` 提供强制更新界面

### 客户端动态光源

默认关闭。在「YouzaiWorldCore 设置 → 界面外观」开启「启用动态光源」，或使用 `/yzwc function dynamic_lights [true|false]`（无参数查询）。开启后能看到自己及原版客户端跟踪范围内其他玩家携带光源照亮的区域；每位玩家独立决定是否显示，双方开启即可相互看到。支持双手／头部装备的发光方块物品、掉落光源物品、燃烧实体及烈焰法杖。不改变服务端光照或刷怪规则。使用光影或其他动态光源模组时建议保持关闭。支持范围、性能和联机验收见 [动态光源说明](docs/DYNAMIC_LIGHTS.md)。

### 37. YZUI 界面系统 ★新增

开启 YZUI 后，Esc 暂停菜单与设置页共用单列圆角列表，名称靠左、图标靠右。账户管理位于选项和退出之间，宽屏右侧显示玩家预览。按钮图标统一等比绘制，退出使用门与箭头图标，原版返回、进度、统计、选项与退出流程继续使用。详见 [暂停屏幕说明与验收](docs/YZUI_PAUSE.md)。

从 **Esc → 统计信息** 打开常规、物品和生物三页。各页分别记住搜索词和滚动位置。点击物品表头可依次切换降序、升序和默认顺序。关闭 YZUI 后使用原版统计页。

附魔台、织布机、制图台、切石机、砂轮和信标也采用同款主题卡片、槽位、选项与右上角关闭图标，保留原版书本动画、旗帜及地图预览和全部菜单交互。信标保留效果层级、二级升级及付款确认流程；酿造台沿用已有界面。详见 [工作方块界面说明与验收](docs/YZUI_WORKSTATIONS.md)。

在「界面外观 → UI 偏好」选择**全新布局**（默认）、**原版布局**（只替换按钮）或**原版 UI**，点击下拉框右侧出现的勾号应用。选回当前值即可撤销选择。

「使用 OPPO Sans 字体」默认关闭，三种布局都可单独开关。开启后，界面正文使用 **OPPO Sans Bold**，加粗文字使用 **OPPO Sans Heavy**。关闭后沿用游戏或资源包字体，独立启动窗口使用系统字体。

全新布局使用无阴影的 Material Design 3 浅色或深色主题。弹窗底色不透明，操作图标共用内置的完整 MDI 图标库。[独立启动窗口](docs/YZUI_TITLE_LOADING.md)在模组加载完成后填满波浪进度条，游戏窗口单独显示资源加载进度。启动窗口、世界加载和音乐页共用[七种轮廓的几何加载动画](docs/images/yzui-loading.gif)。开关、下拉框和浮层滚动条参照 `picpony-front`，静止时仅显示半透明手柄。详见[控件预览与验收](docs/YZUI_MD3.md)。

选择全新布局时，原版通知采用无描边的圆角卡片，从屏幕边缘短距离滑入并淡显。邮件、称号、账户、装扮和音乐页的网络错误通过原版通知队列提示。按钮保留点击涟漪，开关、输入框和滑块不播放涟漪。

[设置中心](docs/YZUI_SETTINGS.md)和 ModMenu 独立设置页共用顶部分页栏与下方分组列表。标签可横向滚动或拖动；用左右键移动焦点，按回车或空格切页。顶部搜索跨页查找，清空搜索会回到之前的浏览位置。

**应用原版 UI 后**，原版标题、暂停、选项、加载、容器、物品栏和侧边栏计分板恢复原有绘制。原版选项页标题下保留通栏的 YouzaiWorldCore 设置入口，视场角和在线选项下方可直接调节主音量和音乐音量。模组自有页面继续使用所选主题和控件，切页立即完成。原有动画偏好保留，重新开启后生效。可从 Shift+F → 设置 → 界面外观或 ModMenu 的 YouzaiWorldCore 设置重新开启。YZHUD 仍由独立开关控制。

#### 37.1 物品栏屏幕

`InventoryScreenSwitchMixin` 拦截 `Gui#setScreen`，在 YZUI 开启时将原版屏幕替换为自定义实现（`InventoryScreen` → 按游戏模式分流；`CreativeModeInventoryScreen` → YZUI 创造屏）：

- **`YzuInventoryScreen`（生存物品栏）**：沿用原版 `InventoryMenu` 固定槽位坐标，仅外观改为 YZUI 圆角风格——半透明主题面板、圆角槽位背景（悬浮高亮）、褐色副手槽底色；配方书打开时于左侧渲染 YZUI 风格配方书面板，切换按钮置于副手槽上方
- **`YzuCreativeInventoryScreen`（创造物品栏）**：完全自绘的创造屏（356×168），使用原版创造搜索标签中的完整物品变体，含分类标签页（每页配色独立）、搜索框（跨会话记忆上次搜索文本）、9×7 物品网格 + 右侧滚动条，以及右栏的玩家 3D 模型、装备 2×2 与副手槽、3×9 生存物品栏、底部快捷栏
- **Mouse Tweaks 手势**：生存物品栏及创造屏右侧背包支持右键持物拖拽逐个分发、左键取物后拖拽收集同类、Shift+左键拖拽连续快速移动（持物时只移动同类），以及在主背包与快捷栏之间滚轮逐个推出/拉入
- **创造模式原版操作**：左侧物品网格支持 Q / Ctrl+Q 丢弃、F 放入副手、1–9 放入快捷栏、选取方块键克隆；右侧真实背包通过创造模式槽位同步协议执行，避免装备与快捷移动产生幽灵物品

#### 37.2 HUD 组件

`HealthBarMixin` 取消原版 `Hud#extractPlayerHealth` / `extractFood` / `extractArmor` / `extractAirBubbles` 四项渲染，改由 `client/hud/` 下的自定义渲染器绘制长条状进度条；`HotbarMixin` 取消原版 `extractItemHotbar`，改由 `HotbarRenderer` 绘制 YZUI 热键栏（190×26 圆角面板 + 9 个 18×18 圆角槽位 + 数字键编号 + 平滑动画选中高亮框 + 褐色副手槽 + 攻击冷却指示器，滚轮方向经 `ScrollHotbarInputMixin` 传入支持跨边界包装动画）：

| 渲染器              | 替换对象   | 特性                                                                                                                                        |
| ------------------- | ---------- | ------------------------------------------------------------------------------------------------------------------------------------------- |
| `HealthBarRenderer` | 爱心血条   | 85×5 长条 + 「当前/最大」文字；手持食物时右侧闪烁预估恢复量叠加层；伤害吸收金色叠加；中毒（紫色垂直条纹）/ 凋零（灰黑水平条纹）状态条纹指示 |
| `FoodBarRenderer`   | 鸡腿饥饿值 | 长条化，配合 `FoodDataExhaustionAccessor` 读取消耗度                                                                                        |
| `ArmorBarRenderer`  | 盔甲图标   | 长条化                                                                                                                                      |
| `OxygenBarRenderer` | 氧气气泡   | 长条化                                                                                                                                      |

[YZHUD 布局编辑器](docs/YZUI_MD3.md#游戏内-hud-和布局编辑)支持独立调整背包、装备栏、状态效果、记分板、小地图、音乐、指引手册与聊天。用顶部分页栏或直接点击选中组件，拖动预览调整位置。滑块分别控制全局透明度、当前组件缩放和组件透明度。重置只修改预览；保存后生效，取消或 Esc 恢复原值。

`ScoreboardSidebarMixin` 在开启 YZUI 时使用主题色分组记分板，保留原版目标选择、隐藏条目过滤、分数排序、队伍前后缀和数字格式。关闭 YZUI 后记分板沿用原版样式和位置，在编辑器中置灰锁定。未锁定缩放的布局按归一化位移保存；调整组件缩放后，相应位置按像素锁定。

`InventoryHudMixin` 还会在左下角绘制物品栏、装备与状态效果面板。三个面板以 1920×1080、界面尺寸 3 对应的 640×360 GUI 坐标为设计基准，根据当前 GUI 宽高的较小缩放比统一缩放，使面板、槽位、物品、图标、文字与间距在不同分辨率、窗口大小和界面尺寸下保持一致比例。状态效果面板位于装备栏右侧、物品栏上方，仅在玩家拥有状态效果时显示；面板底边固定并随效果数量向上增长，按获得顺序自下而上列出效果图标、名称、罗马数字等级与剩余时间，最后 10 秒对应的完整行或简略单元格闪烁，并替代原版右上角效果图标。面板最多占用 13 行；超过 13 个效果后，从最底行开始依次压缩为 2、3、4 个简略单元格，填满 4 个后才继续压缩上一行；简略行内新效果在左、旧效果在右。简略单元格省略名称与等级，只在图标右下角叠加剩余时间；最多显示最新 52 个效果，保证新获得的效果优先可见。

装备栏面板底部依次显示箭矢总数（普通箭、药水箭与光灵箭）、烟花火箭总数（合并所有飞行时间与烟花效果组件）以及背包和快捷栏空位数。

三个面板均带有连续动画反馈：物品进入空槽时淡入闪烁，离开槽位时淡出缩小；物品或指示器数量增加时图标与文字同步弹性闪烁；装备和道具的剩余耐久不高于 10% 时逐渐增强摇晃。状态效果新获得时拉伸淡入，移除时收缩淡出，因新增、移除或行压缩产生的位置与宽度变化会平滑滑动。额外反馈包括数量增加的绿色高光、耐久修复的青色脉冲，以及低耐久时的红色呼吸警告。

#### 37.3 上下文栏与配方书

- **`ContextualBarMixin`**：对经验条（`ExperienceBar`）、定位条（`LocatorBar`）、跳跃条（`JumpableVehicleBar`）取消原版精灵表背景，替换为 YZUI 圆角填充条（宽度与原版 `ContextualBar#WIDTH` = 182 一致），同时保留 `LocatorBar` 的航点指示器渲染；经验数值文字居中显示于血条与饥饿条区域内
- **配方书**：全新布局的分类栏使用主菜单同款分组列表，配方格之间留有间距。两种 YZUI 布局都使用配方过滤开关、知识书与翻页图标。展开或收起时，主面板和槽位同步平移。
- **酿造指南**：全新布局下随酿造台面板一起开合，列表翻页沿用设置页的滑动与渐隐效果。

### 38. 隐形物品展示框 ★新增

两个自定义物品，放置后展示框实体为隐形状态（仅展示其中的物品），适合装饰与展示墙：

| 物品                                                  | 合成配方                            |
| ----------------------------------------------------- | ----------------------------------- |
| **隐形物品展示框**（`invisible_item_frame`）          | 物品展示框 + 幻翼膜（无序合成）     |
| **隐形发光物品展示框**（`invisible_glow_item_frame`） | 发光物品展示框 + 幻翼膜（无序合成） |

由 `InvisibleItemFrameItem` / `InvisibleGlowItemFrameItem` 重写 `useOn`，自行完成放置位置校验、附着面计算与实体生成，并在生成后设置隐形标记；收录于创造标签页的「悠哉世界 → 实用物品」分组。

### 39. Technoblade 纪念皇冠 ★新增

彩蛋功能：将猪命名为 **`Technoblade`** 后，其头顶会渲染一顶皇冠（成年 / 幼年两套模型与纹理）。

- **实现**：`TechnoCrownFeatureRenderer` 作为 `RenderLayer` 由 `PigRendererMixin` 在 `PigRenderer` 构造末尾挂载；`PigRenderStateMixin` + `RenderCrownDuck` 访问器每帧根据自定义名称计算皇冠可见性
- **纹理**：`assets/minecraft/textures/entity/pig/technocrown_adult.png` / `technocrown_baby.png`
- 改编自 thecolonel63 的 technomodel（MIT 许可）

### 40. 音乐唱片系统 ★新增

基于 MC 26.2 全新的 `JUKEBOX_PLAYABLE` DataComponent + `JukeboxSong` datapack registry 系统实现的音乐唱片物品。

- **唱片**：`music_disc_cloud_genshin`（《云·原神》宣传曲），Epic 稀有度，时长约 47 秒
- **实现**：物品通过 `Item.Properties.jukeboxPlayable(ResourceKey<JukeboxSong>)` 注入播放能力；`JukeboxSong` 定义于 `data/youzaiworldcore/jukebox_song/cloud_genshin.json`；对应的 `SoundEvent`（`youzaiworldcore:cloud_genshin`）由 `ModSoundEvents` 在模组初始化时注册到 `BuiltInRegistries.SOUND_EVENT`
- **收录**：位于创造标签页的「悠哉世界 → 实用物品」分组

### 41. Meme 画作系统 ★新增

12 张自定义画作，收录于统一创造标签页（`youzaiworldcore:youzai_world`）中的「画作」分组。

- **画作**：`meme_01`–`meme_12`，Uncommon 稀有度，每张 1×1 至 4×4 不等
- **注册**：通过 `PaintingVariant` 在 `data/youzaiworldcore/painting_variant/` 下定义，纹理位于 `assets/youzaiworldcore/textures/painting/`
- **掉落**：破坏自定义画作时掉落对应物品（原版画作破坏不掉落），由 `MemePaintingDropMixin` 实现

### 42. 工具信息覆盖（Tool HUD Overlay）★新增

客户端 HUD 增强（`client/hud/ToolInfoOverlay`）。每 10 tick（0.5s）在动作栏显示一行工具信息，随手持状态自动刷新：

- **时钟**：游戏时间 + 天数
- **指南针**：8 方向方位指示
- **追溯指针**：上次死亡坐标 + 维度

由 `FunctionToggleClientState` 的 `tool_info_overlay` 个人开关控制（默认开启，服务端权威经 `FunctionToggleSyncPayload` 同步）。

### 43. 单玩家功能开关系统 ★新增

为偏好功能提供服务端权威的个人开关，状态由 `FunctionToggleManager` 按 UUID 持久化至 `yzwc/server/config/user_settings/<UUID>.json` 的 `function_module` 分节，共 7 个键（默认全开）：`ladder_extend_downward`（潜行放梯子向下延展）、`crop_xp_drop`（作物经验）、`tool_info_overlay`（工具信息 HUD）、`block_animation`（方块环境粒子）、`crafting_sound`（合成音效）、`item_sparkle`（掉落物电火花）、`damage_numbers`（伤害跳字）。客户端渲染类开关经 `FunctionToggleSyncPayload`（S→C）同步；伤害跳字直接在服务端按接收玩家过滤，关闭者不再收到 `DamageNumberPayload`。命令 `/yzwc function <key> [true|false]`（缺省查询），`damage_numbers` 为自助开关，其余需 `function.set`（OP 4）。

---

### 44. 悠哉地图（YZMAP）

参考 Conflux Map 的功能说明独立实现游戏内地图，不引入其代码、资源或依赖。

- **小地图与全屏地图**：圆形、方形、圆角边框，旋转、缩放、拖动、区块网格、坐标与群系信息。小地图以 960×540 GUI 单位为设计基准等比缩放到当前界面尺寸，占屏比例不随「界面尺寸」设置变化（`size` 即该基准下的边长，设置页会同时显示实际显示尺寸）。
- **全屏地图布局**　底图铺满窗口，左侧提供缩放和回中。底部的设置、路径点、玩家、雷达和维度按钮按主菜单样式横向连接，每行居中。五个入口都从右侧滑出全高侧栏。右侧可查看本人在当前区块探索过的地下层。鼠标悬停在地图上时，顶部居中显示指针所在位置的坐标和群系。小地图和全屏地图都用头像与朝向箭头显示玩家位置。左键标点打开详情，右键地图可从菜单新建路径点。点击遮罩收起侧栏，`Esc` 逐层返回。
- **玩家共享面板**　右侧「位置共享」面板提供可见玩家、共享名单、收到申请、黑名单四个带数量的分页，支持名称／UUID 搜索、头像与在线状态、定位／跟踪，以及独立的在线玩家选择列表。顶部明确选择「仅共享名单」或「所有人（黑名单除外）」；开放模式下移出名单不会停止共享，需使用拉黑。操作等待服务端确认，展示成功、拒绝或超时结果，列表刷新保留搜索与焦点；窄窗口使用紧凑卡片。名单与模式存于服务端地图 SQLite 的玩家作用域，请求仅在本次开服有效；服务端按接收者过滤位置，原位置共享总开关仍有效，地图图标显示开关不影响此管理列表。
- **路径点覆盖列表**　路径点按钮、`U` 和 `/yzwc map waypoints` 均打开右侧双列管理器。右键路径点卡片可直接打开操作菜单，删除需要二次确认。管理器保留维度分类筛选、搜索、创建时间、坐标及固定选中操作区；批量移动至自建分组也在覆盖层内完成，定位及打开详情复用原地图。普通点详情支持分享坐标、分类编辑及点击铅笔后编辑私人描述，以勾选保存；底部提供追踪。
- **地图右侧面板**　维度按服务器维度池分组，以双列按钮切换，目标图标标识玩家当前所在维度。从地图右键菜单、`N`、`/yzwc map add` 或路径点列表新建路径点时，表单从右侧滑入，底部可选“创建”或“创建并追踪”。路径点详情支持重命名、坐标复制和自建分组选择。私人描述支持多行输入，按存档保存在客户端地图 SQLite 的私人描述记录，不会公开。锚点可另存为私人路径点、通过原锚点协议重命名／取消激活记录，以及传送或导航；传送费用与维度限制仍沿用锚点规则。面板内可滚动，遮罩消失后恢复地图拖动和缩放。地图会话包新增维度池信息，客户端与服务端须同时更新。
- **地图快捷设置**　右侧栏直接在当前地图上展开，保留位置和缩放。列表支持滚动，可切换标记显示并选择是否记住上次查看的位置。隐藏标记时也会关闭对标记的点击。底部“更多设置”打开完整设置页。
- **路径点管理**：左侧维度／分组树与右侧路径点卡片始终同页显示，两栏独立滚动；保留搜索、坐标、创建时间、定位、导航、排序、显隐、聊天坐标分享。玩家可创建、编辑名称／图标和删除最多 64 个自建分组，从内置八种图标中选择，多个分组可共用图标；三个路径点编辑入口共用分页选择页。死亡点分组默认存在，不可编辑或删除，死亡点自动归组；其余新点默认未分组。删除自建分组需二次确认，其中所有维度的地点转入未分组，地点及描述保留。分组与私人路径点按存档保存在本机，各维度共用、仅本人可见，不影响其他玩家；管理器、搜索和提示同步使用分组名称与图标；地图和世界标点使用地点自身颜色的圆点，不随分组图标改变。旧固定分组移除，已有地点仍保留。
- **探索层记录**：依据玩家实际进入的地下区块记录现有八格高度分段，不根据服务端批量采样或浏览选择解锁。记录按服务器存档保存于客户端地图 SQLite 的 `explored` 表，每 10 秒合并写盘并在切服／断线前保存；最多保留 65536 条区块层记录。旧数据不会从缓存自动补记探索历史。路径点快照包增加了独立的本人锚点列表，客户端与服务端需一起更新。
- **主题适配**：跟随 YZUI 明暗主题和视觉风格；分组图标使用英文文件名和保留原透明轮廓的白色蒙版，按普通、选中和禁用状态实时着色；地图及导航显示路径点自身颜色的圆点，信标光柱使用同色；小地图位置由 YZHUD 拖拽布局控制，并跟随 HUD 透明度。
- **地图设置精简**：日常页保留十个入口，外观、地图信息和生物类别分别在分类菜单调整；标记显示合并为隐藏／仅图标／图标＋文字。已驯服生物并入友好类别，头像、目标高亮、下方文字、光照和服务端订阅固定启用。高级页按地形诊断及导航参数分组，不重复日常开关。共享位置改为玩家面板中的单一开关，显示服务端确认状态；关闭保留名单和黑名单，世界内导航保持独立。共享状态使用 `map_social_v2`，客户端与服务端需同时更新。
- **地图图层**：地表、自动洞穴、固定高度、顶层/下界顶板，以及群系和服务端区块加载状态叠加。自动洞穴判定累计玩家头顶上方的有效遮挡：不超过 4 格视为地表，达到 5 格才切换地下；空气、树叶、玻璃和地表水不计数，间隔不重置累计值。所有维度及地下探索记录采用同一判定。
- **路径点与导航**：仅本人私人点和已激活锚点、搜索与分组；新建私人点自动分配颜色，点击颜色编辑入口后打开色图，支持点击或拖动选色、实时预览与 RGB 输入；死亡记录、主世界/下界 1:8 坐标投影、世界内按保存 XYZ 定位的彩色圆点和同色信标光柱、计入高度差的三维距离标签与边缘方向提示；光柱向上下两侧延伸，进入 5 米范围隐藏世界标点及光柱，导航到达真实维度的目标时自动取消追踪；F10 同时切换世界内标点与光柱。
- **雷达**：全屏「雷达」以纹理图标网格列出全部已启用的生物种类，支持名称／注册 ID 搜索，附近没有的种类也可选择。选中后在玩家模拟距离内持续查找该种类的全部生物，仅将与玩家处于同一实际图层的生物在全屏地图与小地图同时高亮；地表与地下分开，地下还需处于同一 8 格高度段，雷达页不显示已找到的生物数量。小地图视口外的同层目标显示边缘方向提示，可取消定位或查看整片范围。配套服务端查询现有实体索引，补充原版客户端跟踪范围外的位置；查询范围取客户端设置与服务端模拟距离的较小值，不加载或生成区块。普通生物标记同样使用从模型头部及实际纹理提取的小图标，兼容资源包；非立方体模型使用原版 GUI 纹理渲染。玩家头像与实体类别开关继续可用。
- **坐标分享**：保留复制坐标和聊天草稿分享；移除绘图、移动轨迹、所有地图数据导入导出（包括本模组格式）及 PNG 导出。
- **服务端共享**：已探索地形随存档保存，提供可关闭的玩家位置共享及本人已激活锚点。公共路径点和结构自动标记已移除，旧标记不再显示；路径点通过聊天草稿分享名称、坐标和维度，不自动同步到其他玩家地图。地图传送默认关闭，仍校验认证和权限。

默认快捷键：`M` 地图、`H` 小地图开关、`N` 建点、`U` 路径点、`J` 路径点显隐、`Y` 图层、`[`/`]` 缩放、`,` 设置、`F9` 刷新、`F10` 世界内标点显隐，均可在控制设置中重绑。

客户端显示、布局、私人记录与地形使用 `yzwc/client/map_module/map.db`。服务端配置使用 `yzwc/server/data/map_module/map.db`，世界地形使用 `<world>/data/yzwc/data/map_module/map.db`。游戏内地形共享启用时，服务端从已有区块文件生成地表、顶板与地下切片。YZApi 后台地图和在线玩家位置由 ElementsPanel 提供。详见[悠哉地图说明](docs/YZMAP.md)。

### 45. 玩家传送请求（/tpa）★新增

`/tpa <玩家名>` 向在线玩家发起一次传送请求，对方确认后发起者被传送到其身边。

- **确认条**：被请求玩家的界面顶部居中弹出确认条——图标先从屏幕上方飞入，落位后停顿 0.1 秒再向右侧展开内容，整组保持水平居中；图标为 MDI 双向箭头，内容为「某某请求传送到你身边」与「按 Y 同意 · 按 N 拒绝」，内容区下沿有一条剩余时间条，随时间从右向左缩短。确认条绘制在原版 Toast 层，打开任何界面时都位于最上方。
- **按键**：`Y` 同意、`N` 拒绝，按键被消费后不会再触发同名快捷键（`Y` 图层、`N` 建点）；聊天框等输入界面打开时不响应，避免吞掉输入。
- **规则**：请求有效期 60 秒，超时后确认条自动收起、服务端按过期处理；同一发起者 5 秒冷却；同一目标只保留最新一条请求，旧请求的发起者会收到替换提示；发起者掉线时请求作废。
- **权限**：`youzaiworldcore.command.tpa`，LuckPerms 未设置该节点时回退为所有玩家可用。
- **实现**：服务端 `TpaManager` 在内存中保存请求，`TpaRequestPayload`（S2C）/ `TpaResponsePayload`（C2S）传递请求与结果，同意后调用 `ServerPlayer#teleportTo` 跨维度传送；客户端 `TpaToast` 负责动画与按键，结果通过聊天栏告知双方。

---

### 游玩指引手册

默认按 `L` 打开 YZUI 指引树，可在原版控制设置中修改按键。支持路线切换、拖动缩放、搜索、节点详情、JEI 制作途径、Wiki / 图片引用、手动追踪和未领取奖励直达；其余原版与数据包进度独立展示。指引 HUD 显示当前节点与奖励预览，复用现有 HUD 布局编辑，完成时播放动画和音效。

内置 **29 条路线、394 个节点**，覆盖原版、机械动力、农夫乐事与附属、森罗系列、暮色森林、精妙背包和 Macaw 系列。支持分支汇合、多前置 AND / OR 及提前记录条件；缺少对应模组时隐藏路线。经验自动发放，物品、等级和限时效果手动领取，并用红点提醒。

`/yzwc guide_book` 查询本人状态。管理员可重置、查询、修改完成或奖励开关，以及撤销本人上一条修改指令。取消与撤销保留已发放历史；重置清除历史，允许再次完成并领奖，已有奖励不追回。数据保存于 `<world>/data/yzwc/data/guide_book_module/<UUID>.json`；路线由 `data/<namespace>/guide_book/{route,node}/` 定义，支持原版 `/reload`。指令、Java / MCFUNCTION 条件接口和验证记录见 [手册说明](docs/GUIDE_BOOK.md)，内容版本见 [覆盖清单](docs/GUIDE_BOOK_COVERAGE.json)。

---

### 统一玩家数据备份

服务端按系统时区每天凌晨 04:00 开始备份。当日 04:00 后开服会补做当天的备份。正常关服在游戏保存完成后额外生成一份归档。游戏捕获到崩溃时也会尝试归档。遇到强制终止或断电，下次开服会用磁盘上已保存的数据补做崩溃归档。

每个模块都把归档写到 `<世界>/data/yzwc/backup/<模块>/backups/`。每日文件名为 `daily-YYYY-MM-DD.zip`，关服和崩溃文件名分别以 `shutdown-` 和 `crash-` 开头，后接毫秒时间戳。完整批次可一起还原。每个世界合计保留最近 15 次备份，超过上限时从最早一批开始清理，并删除该批的各模块 ZIP。

| 模块 | 保存内容 |
| --- | --- |
| `pet_module` | 宠物注册表 |
| `skill_module` | 冒险等级与属性加点 |
| `dimensional_inventories_module` | 各池玩家存档、切换恢复档和当前原版玩家档案 |
| `status_module` | 模组统计缓存和原版玩家统计 |
| `double_doors_module` | 玩家双开门开关 |
| `function_module` | 玩家功能开关 |
| `teleport_anchor_module` | 玩家传送锚点列表 |
| `map_module` | 地图共享规则和本地最近位置 |

`/yzwc backup list [模块]` 查看最近的备份编号，省略模块时显示完整批次。执行 `/yzwc backup restore <模块|all> [备份编号]` 安排还原。每日归档可用日期选择，例如 `2026-11-27`。关服或崩溃归档使用列表中的完整编号，例如 `shutdown-2026-11-27_20-30-00_000`。省略编号使用最新可用备份。

服务端下次启动时还原所选备份中的全部玩家数据，并移除选中模块在该备份之后新增的记录。技能、双开门、功能开关与地图共享规则存于服务端公共目录，恢复这些数据会影响同一游戏目录下的其他存档。

账户、邮件、皮肤披风和已上传的云端统计由独立的 YouzaiWorldApi 保存。统一备份的范围是 Core 服务端本地玩家数据。

## 📜 指令树

所有指令以 `/yzwc` 为根命令。标注 **（客户端命令）** 的玩法子命令解析参数并转发，权威逻辑由服务端数据包接收器执行；聊天配色等本机显示设置由客户端直接处理。

```
/yzwc
├── guide_book  # 所有人查询本人路线状态
│   ├── reset all | reset only <player>
│   ├── view node <node_id> | view player <player> [node_id]
│   ├── set all <node_id> <true|false> | set only <player> <node_id> <true|false>
│   ├── set reward all <node_id> <true|false> | set reward only <player> <node_id> <true|false>
│   ├── undo  # 撤销本人上一条修改指令，限一次
│   └── criterion <players> <node_id> <criterion>  # 原版函数提交条件
│
├── backup list [模块] | restore <模块|all> [备份编号]  # 玩家数据备份，管理员
│
├── chat_style [plain|gradient]  # 本机聊天配色，默认 plain；省略名称查询
│
├── map [settings|waypoints|add|refresh]  # 本机地图入口
│   ├── position <show|hide>
│   ├── stats
│   └── upload  # 管理员手动上传后台地图
│
├── teleport_world <targets> <dimension> [x] [y] [z] [yRot] [xRot]
│   ├── 权限：youzaiworldcore.command.teleport_world（OP 4）
│   └── 示例：/yzwc teleport_world @p minecraft:overworld 0 64 0
│
├── open_menu <menu_name> [target]
│   ├── 权限：youzaiworldcore.command.open_menu（OP 4）
│   ├── 可选菜单：main / switch_world / settings / about_me
│   └── 示例：/yzwc open_menu main
│
├── world_pool
│   ├── 权限：youzaiworldcore.command.world_pool（OP 4）
│   ├── teleport <targets> <pool_id>     → 传送到指定维度池
│   └── list                             → 列出所有维度池
│
├── teleport_anchor list [player]
│   ├── 权限：youzaiworldcore.command.teleport_anchor（OP 4）
│   └── 列出传送锚点（含可点击传送链接）
│
├── event
│   ├── naturally_charged_creepers
│   │   ├── enable [true|false]           → 开启/关闭天然带电苦力怕（缺省查询）
│   │   └── settings chance [double]      → 设置带电概率 0.0~1.0（缺省查询）
│   ├── trial_vault
│   │   └── enable [true|false]           → 开启/关闭试炼宝库无限领奖（缺省查询）
│   ├── laowu
│   │   ├── enable [true|false]           → 开启/关闭老吴贴贴全局开关（缺省查询）
│   │   └── settings cd [seconds]         → 设置/查询老吴贴贴冷却时间（≥60s）
│   ├── death_sound enable [true|false]       → 死亡音效（缺省查询）
│   ├── jukebox_loop enable [true|false]      → 唱片机循环（缺省查询）
│   ├── baby_zombie_weak enable [true|false]  → 幼年僵尸弱化（缺省查询）
│   ├── wither_skull_drop enable [true|false] → 凋零头颅必定掉落（缺省查询）
│   ├── trident_void_protect enable [true|false] → 三叉戟虚空保护（缺省查询）
│   ├── crop_xp_drop enable [true|false]      → 作物经验掉落（缺省查询）
│   └── 权限：.query（所有人）/ .set（OP 4）
│
├── pet <args...>                         ← （客户端命令，整体转发至服务端）
│   ├── list                                          → 列出自己的宠物与受信任宠物
│   ├── set <内部名> rename <新显示名>                 → 重命名（主人）
│   ├── set <内部名> mode <模式>                       → 按物种切换行为模式
│   ├── set <内部名> trust add|remove <玩家> | trust list → 信任管理
│   ├── set <内部名> release_life [force]              → 放生（需二次确认）
│   ├── set <内部名> transfer <新主人>                 → 转让所有权
│   └── highlight <内部名>                            → 高亮定位（发光 5 秒）
│
├── mail <args...>                         ← （客户端命令，整体转发至服务端）
│   ├── send_mail                                    → 打开发布邮件 GUI（需邮件权限）
│   ├── sent                                        → 打开已发送邮件管理列表
│   ├── recall <mailId>                             → 撤回已发送邮件
│   ├── purge [player|all]                          → 清理过期邮件
│   ├── list [player]                               → 查看指定玩家信箱
│   └── pull <mailId>                               → 服务端控制台从 Api 拉取后台新邮件（MCSM 自动执行）
│
├── function dynamic_lights [true|false]  ← 本机动态光源，默认关闭；省略参数查询
│
├── function invisibility <true/false>    ← （客户端命令）
│   ├── 权限：youzaiworldcore.command.function.invisibility（OP 4）
│   └── 限制：必须在创造模式
│
├── function double_doors <true|false>    ← （客户端命令）
│   ├── 权限：youzaiworldcore.command.function.double_doors（玩家自身，所有人可执行）
│   └── 缺省查询自身状态；新玩家默认启用，状态持久化至 double_doors_players.json
│
├── function ladder_extend_downward [true|false]  ← 潜行放梯子向下延展（个人开关，默认开启）
├── function tool_info_overlay [true|false]       ← 工具信息 HUD（时钟/指南针/追溯指针，默认开启）
├── function block_animation [true|false]         ← 方块环境粒子（信标/酿造台/附魔台/龙蛋，默认开启）
├── function crafting_sound [true|false]          ← 合成音效（默认开启）
├── function item_sparkle [true|false]            ← 掉落物电火花粒子（默认开启）
│
├── function damage_numbers [true|false]
│   ├── 权限：youzaiworldcore.command.function.damage_numbers（玩家自身，所有人可执行）
│   └── 缺省查询自身状态；新玩家默认启用，状态持久化至 function_toggles.json
│
├── reload
│   ├── 权限：youzaiworldcore.command.reload（OP 4）
│   └── 运行时重载账户数据和配置
│
├── afk                                     ← （服务端命令）
│   ├── 权限：youzaiworldcore.command.function.afk（自身切换）/ 管理权限（status/list/settings）
│   ├── (无参数)                            → 手动切换 AFK 状态
│   ├── status [player]                    → 查询自身/他人 AFK 状态
│   ├── list                               → 列出所有 AFK 玩家（需管理权限）
│   └── settings <key> <value>             → 运行时修改 AFK 配置（需管理权限）
│
├── account
    ├── 📋 玩家命令：
    │   ├── register <password> <confirm>           ← 注册（4-128 字符）
    │   ├── login <password>                        ← 登录（5 次上限，超限冷却 5 分钟）
    │   ├── logout                                  ← 登出（隐身状态下禁止）
    │   ├── deactivate <password>                   ← 注销账户
    │   └── change_password <old> <new> <confirm>   ← 改密
    │
    └── 🔧 管理员命令（OP 4）：
        ├── mgr create <player> <pass> <confirm>         ← 创建离线账户
        ├── mgr reset_password <player> <pass> <confirm> ← 重置密码
        ├── mgr delete <player>                          ← 删除账户
        └── mgr login_cooldown
            ├── (无参数)         ← 显示当前冷却设置
            ├── set <seconds>    ← 设置（-1=永不，0=永久，>0=秒数）
            ├── status <player>  ← 查询锁定状态
            └── unlock <player>  ← 解锁账户
├── status
│   ├── <player> list                          → 查看该玩家统计（权限 .query）
│   ├── upload                                  → 触发统计上传（仅服务器后台终端）
│   └── 权限：.query（OP 4；upload 仅后台终端）
└── update [check]
    ├── 权限：youzaiworldcore.command.update（OP 4）
    └── 检查模组更新（拉取远程版本信息，反馈普通/强制更新与下载链接）
```

> **根命令 `/tpa`**：`/tpa <玩家>` 与 `/yzwc` 并列注册，向在线玩家发起传送请求（权限 `youzaiworldcore.command.tpa`，未设置时所有玩家可用）；对方在界面顶部确认条按 `Y` 同意、`N` 拒绝，同意后发起者传送到对方身边。

> **客户端命令说明**：`/yzwc chat_style` 直接修改本机显示配置并刷新聊天记录。`/yzwc pet`、`/yzwc mail`、`/yzwc function invisibility`、`/yzwc function double_doors` 均在客户端注册，仅负责解析参数并通过对应 C→S 数据包（`PetCommandPayload` / `MailComposeOpenPayload` 等邮件包 / `InvisibilityPayload` / `DoubleDoorsTogglePayload`）转发；服务端持有权威状态与权限判定。`/yzwc md`、`/yzwc function damage_numbers` 及其他没有客户端执行器的服务端分支经命令分流原样发送，由服务端检查参数和权限，无需同步客户端占位镜像名单。详见 [命令分流说明](docs/COMMAND_ROUTING.md)。

### 权限节点一览

| 权限节点                                                    | 说明                                   | 回退等级                |
| ----------------------------------------------------------- | -------------------------------------- | ----------------------- |
| `youzaiworldcore.command.teleport_world`                    | 跨维度传送                             | OP 4                    |
| `youzaiworldcore.command.open_menu`                         | 打开 GUI 菜单                          | OP 4                    |
| `youzaiworldcore.admin.menu`                                 | 访问游戏内管理菜单                     | OP 4                    |
| `youzaiworldcore.command.netmusic.mgr` | 管理网易云音乐模块与房间 | OP 4 |
| `youzaiworldcore.command.reload`                            | 模组重载                               | OP 4                    |
| `youzaiworldcore.command.backup.admin`                      | 查看和还原玩家数据备份                 | 原版管理员              |
| `youzaiworldcore.command.guide_book.admin` | 手册管理与函数条件提交；无参数查询所有人可用 | 原版管理员 |
| `youzaiworldcore.command.world_pool`                        | 维度池管理                             | OP 4                    |
| `youzaiworldcore.command.md`                                | 动态维度创建、绑定、重置、删除和导入       | OP 4                    |
| `youzaiworldcore.command.teleport_anchor`                   | 传送锚点管理                           | OP 4                    |
| `youzaiworldcore.command.tpa`                               | 玩家传送请求 `/tpa`                    | 所有玩家                |
| `youzaiworldcore.command.map.teleport` | 地图坐标传送 | OP 4，且配置开启 |
| `youzaiworldcore.command.function.invisibility`             | 隐身功能                               | OP 4                    |
| `youzaiworldcore.command.function.double_doors`             | 双开门功能（自身开关 / 查询）          | 所有人（仅自身）        |
| `youzaiworldcore.command.function.damage_numbers`           | 伤害跳字显示（自身开关 / 查询）        | 所有人（仅自身）        |
| `youzaiworldcore.command.function.afk`                     | AFK 自身切换                           | 所有人（仅自身）        |
| `youzaiworldcore.command.admin.afk`                        | AFK 管理（status/list/settings）       | OP 4                    |
| `youzaiworldcore.command.event.query`                       | 事件管理查询（省略参数即为查询）       | 所有人                  |
| `youzaiworldcore.command.event.set`                         | 事件管理修改（enable / settings）      | OP 4                    |
| `youzaiworldcore.command.function.query`                    | 个人功能开关查询（省略参数即为查询）   | 所有人                  |
| `youzaiworldcore.command.function.set`                      | 个人功能开关修改（enable 等）          | OP 4                    |
| `youzaiworldcore.command.pet.list`                          | 查看宠物列表                           | 所有人                  |
| `youzaiworldcore.command.pet.set`                           | 宠物设置（重命名/模式/信任/放生/转让） | 所有人（仅自身宠物）    |
| `youzaiworldcore.command.pet.highlight`                     | 高亮宠物                               | 所有人（主人/信任玩家） |
| `youzaiworldcore.command.pet`                               | 宠物模块父权限（基础）                 | OP 4                    |
| `youzaiworldcore.mail`                                      | 邮件系统（发布/已发送/撤回/清理/查看） | OP 4                    |
| `youzaiworldcore.admin.junior`                              | 初级管理员外观称号                     | 无 LuckPerms 时 OP 管理员解锁全部三级 |
| `youzaiworldcore.admin.middle`                              | 中级管理员外观称号                     | 无 LuckPerms 时 OP 管理员解锁全部三级 |
| `youzaiworldcore.admin.senior`                              | 高级管理员外观称号                     | 无 LuckPerms 时 OP 管理员解锁全部三级 |
| `youzaiworldcore.command.status.query`                      | 查看统计                               | OP 4                    |
| `youzaiworldcore.command.update`                            | 更新检查                               | OP 4                    |
| `youzaiworldcore.command.account.mgr.create`                | 创建账户                               | OP 4                    |
| `youzaiworldcore.command.account.mgr.reset_password`        | 重置密码                               | OP 4                    |
| `youzaiworldcore.command.account.mgr.delete`                | 删除账户                               | OP 4                    |
| `youzaiworldcore.command.account.mgr.login_cooldown`        | 登录冷却                               | OP 4                    |
| `youzaiworldcore.command.account.mgr.login_cooldown.status` | 锁定状态查询                           | OP 4                    |
| `youzaiworldcore.command.account.mgr.login_cooldown.unlock` | 解锁                                   | OP 4                    |
| `youzaiworldcore.command.account.mgr.*`                     | 账户管理通配符                         | OP 4                    |
| `youzaiworldcore.command.*`                                 | 所有命令通配符                         | —                       |
| `youzaiworldcore.*`                                         | 全模组通配符                           | —                       |

---

## 🖥️ 菜单与网络数据包

### GUI 菜单 ID

| 内部 ID        | 名称     | 层级              |
| -------------- | -------- | ----------------- |
| `main`         | 主菜单   | 根菜单            |
| `switch_world` | 切换世界 | 主菜单 → 切换世界 |
| `settings`     | 设置     | 主菜单 → 设置     |
| `about_me`     | 关于我   | 主菜单 → 关于我   |

### 容器型 MenuType

| ID                    | 对应方块 |
| --------------------- | -------- |
| `decomposition_table` | 分解台   |
| `fly_beacon`          | 飞行信标 |

### 网络数据包

> 注：`world_pool_teleport` 数据包类位于 `dimensionalinventories` 包，其余位于 `network` 包；邮件相关 18 个数据包亦位于 `network` 包。

| 数据包 ID                   | 方向 | 用途                                                               |
| --------------------------- | ---- | ------------------------------------------------------------------ |
| `open_menu`                 | S→C  | 打开 GUI 菜单                                                      |
| `guide_book_action` | C→S | 请求本人手册状态、打开、追踪和领取奖励 |
| `guide_book_snapshot` | S→C | 有界分片同步定义、本人进度、奖励及原版进度 |
| `world_pool_menu_request`   | C→S  | 请求公开世界目录或申请切换，附请求 ID                              |
| `world_pool_menu_state`     | S→C  | 公开世界名称、模式、可用状态与当前世界                             |
| `world_pool_teleport_result` | S→C | 世界切换结果与原始服务端提示                                       |
| `open_auth_screen`          | S→C  | 打开认证界面                                                       |
| `registration_email_state` | S→C  | 同步邮箱注册步骤、请求结果与倒计时                                 |
| `password_reset_state`      | S→C  | 同步邮箱找回密码的请求结果、会话与倒计时                           |
| `account_management_state` | S→C  | 同步账户快照、改密/换绑/注销结果与换绑验证码倒计时                 |
| `mana_sync`                 | S→C  | 同步魔力值                                                         |
| `level_exp_sync`            | S→C  | 同步冒险等级经验                                                   |
| `damage_number`             | S→C  | 同步实体受击位置与实际伤害值，用于客户端世界空间跳字               |
| `attribute_sync`            | S→C  | 同步玩家属性数据（属性点 / 各项属性 / 等级）                       |
| `teleport_anchor_list`      | S→C  | 发送传送点列表                                                     |
| `teleport_anchor_open_name` | S→C  | 打开传送锚点命名界面                                               |
| `mail_unread_count`         | S→C  | 同步未读数与发布权限（canSend）                                    |
| `mail_player_list`          | S→C  | 返回已注册玩家代号名单（发布页「选取玩家」弹窗）                   |
| `open_mail_compose`         | S→C  | 打开发布邮件 GUI                                                   |
| `mail_list`                 | S→C  | 发送收件箱列表                                                     |
| `mail_sent_list`            | S→C  | 发送已发送邮件列表                                                 |
| `mail_update`               | S→C  | 新增/更新/移除单封邮件                                             |
| `mail_op_result`            | S→C  | 邮件操作结果反馈                                                   |
| `function_toggle_sync`      | S→C  | 同步功能开关状态（双开门等）                                       |
| `laowu_meme_trigger`        | S→C  | 触发老吴贴贴粒子/音效                                             |
| `laowu_meme_stop`           | S→C  | 停止老吴贴贴客户端效果                                            |
| `teleport_stone_interrupt`  | S→C  | 传送石/传送卷轴蓄力中断                                           |
| `in_place_respawn_info`     | S→C  | 同步死亡维度是否允许原地重生及本次等级费用                         |
| `in_place_respawn_result`   | S→C  | 返回原地重生申请的批准或拒绝结果                                   |
| `title_state`               | S→C  | 同步称号目录、本玩家授权与在线玩家佩戴快照                         |
| `registration_email_request` | C→S | 提交邮箱地址或邮箱验证码                                           |
| `password_reset_request`    | C→S  | 提交找回密码邮箱、验证码与新密码                                   |
| `account_management_request` | C→S | 提交账户快照、改密、换绑邮箱或注销请求                             |
| `world_pool_teleport`       | C→S  | 请求维度池传送                                                     |
| `in_place_respawn_request`  | C→S  | 请求消耗等级并在死亡位置重生                                       |
| `teleport_anchor_activate`  | C→S  | 激活传送锚点                                                       |
| `teleport_anchor_teleport`  | C→S  | 请求传送                                                           |
| `teleport_anchor_delete`    | C→S  | 删除传送点                                                         |
| `teleport_anchor_rename`    | C→S  | 重命名传送点                                                       |
| `teleport_anchor_reorder`   | C→S  | 调整排序                                                           |
| `decompose_item`            | C→S  | 分解物品                                                           |
| `fly_beacon_active`         | C→S  | 切换飞行信标                                                       |
| `invisibility_toggle`       | C→S  | 切换 / 关闭自身隐身                                                |
| `attribute_upgrade`         | C→S  | 请求为某项属性加点或降点                                           |
| `double_doors_toggle`       | C→S  | 切换 / 查询自身双开门开关                                          |
| `pet_command`               | C→S  | 转发 `/yzwc pet` 客户端命令至服务端执行                            |
| `trinket_interact`          | C→S  | YZUI 饰品槽交互（放入/取出/交换/快捷移动；仅创造模式信任客户端光标） |
| `inventory_collect`        | C→S  | YZUI 生存物品栏左键拖拽时，将槽位中的同类物品收集到光标             |
| `mail_compose_open`         | C→S  | 请求打开发布邮件 GUI                                               |
| `mail_open`                 | C→S  | 请求收件箱列表                                                     |
| `mail_sent_list_request`    | C→S  | 请求已发送邮件列表                                                 |
| `mail_recall`               | C→S  | 撤回邮件                                                           |
| `mail_purge`                | C→S  | 清理过期邮件                                                       |
| `mail_list_request`         | C→S  | 查看指定玩家信箱                                                   |
| `mail_fetch`                | C→S  | 编辑前拉取单封完整邮件                                             |
| `mail_action`               | C→S  | 打开/已读/星标/领取/删除                                           |
| `mail_admin_send`           | C→S  | 发布邮件                                                           |
| `mail_admin_edit`           | C→S  | 编辑/取消编辑邮件                                                  |
| `mail_player_list_request`  | C→S  | 请求已注册玩家代号名单                                             |
| `afk_heartbeat_v2`          | C→S  | AFK 心跳（输入序号与空闲时间；命令发送前同步基线）                  |
| `afk_state_v2`              | S→C  | AFK 状态与服务端配置的头顶前缀                                    |
| `title_state_request`       | C→S  | 请求刷新当前玩家称号数据                                           |
| `title_equip`               | C→S  | 请求佩戴指定称号；空 ID 表示卸下                                   |
| `map_view_request` | C→S | 订阅指定维度/图层/高度的有限地图视口 |
| `map_action` | C→S | 位置共享开关或受权限保护的传送 |
| `map_session` | S→C | 稳定存档 UUID、地图能力与维度高度信息 |
| `map_tile` | S→C | 一个实际探索区块的颜色、高度、光照与群系快照 |
| `map_waypoints` | S→C | 接收者本人的已激活锚点；旧公共点字段始终为空 |
| `map_live` | S→C | 允许共享的在线玩家位置和可选区块加载等级 |
| `map_mob_query_v2` | C→S | 请求按生物种类查询模拟范围，中心与维度由服务端确定 |
| `map_mob_snapshot_v2` | S→C | 按请求 ID 分包同步生物位置及实际图层，收齐后替换旧快照 |
| `map_action_result` | S→C | 位置共享或地图传送的操作确认 |

---

JEI 的游戏内物品列表、书签、历史、配方页、搜索补全与可选配置界面随 YZUI 外观切换；背包升级页签沿用 JEI 的排除区域。安装要求与验收清单见 [JEI YZUI](docs/YZUI_JEI.md)。

## 🔧 技术栈与依赖

| 依赖                   | 版本                                    | 用途                                   |
| ---------------------- | --------------------------------------- | -------------------------------------- |
| Minecraft              | 26.3                                    | 基础引擎                               |
| Fabric Loader          | 0.20.1                                  | 模组加载器                             |
| Fabric API             | 0.169.0+26.3                            | Fabric 标准 API                        |
| ModMenu                | 21.0.2                                  | 模组菜单集成                           |
| Placeholder API        | 3.2.0+26.3                              | 文本占位符                             |
| Trinkets               | >=4.2.1+26.3、<4.3（`trinkets_updated`） | 饰品槽系统（已核验 4.2.1+26.3，硬依赖） |
| GeckoLib               | 5.5.7+                                  | 实体动画与模型渲染（硬依赖）           |
| Moog's Structure Lib   | 4.1.0-fabric-26.3                        | 声明依赖（村庄结构注入所引用）         |
| Jade                   | 26.3.5+fabric（可选）                    | YZUI 主题集成                          |
| Fabric Permissions API | 0.7.2（内置）                           | 跨模组权限 API                         |
| Reflect / unchecked    | 1.6.4 / 1.9.2（内置）                   | 启动入口点追踪与反射支持               |
| SQLite JDBC            | 3.54.1.0（内置）                        | 地图持久化与各平台原生驱动             |
| ASM / ASM Tree         | 9.11.1（仅编译）                        | 启动字节码转换，运行时由 Loader 提供    |
| LuckPerms              | 5.5（建议运行时）                       | 高级权限控制                           |
| JEI / MezzConfig | 31.25.0.136 / 0.7.1（两端必装） | 配方与物品列表，游戏内 YZUI 主题 |
| MezzConfig GUI | mc26.3-0.6.6（客户端可选） | JEI 配置界面与主题控件 |
| ZXing / JLayer / jFLAC | 3.5.4 / 1.0.1 / 1.5.2（内置） | 本机音乐二维码及音频解码 |

**构建要求**：JDK 25+ · Gradle 9.9.4（Fabric Loom 1.19.7）· 模组版本见 `gradle.properties`。加载范围为 Minecraft 26.3 系列；26.4 需重新核验接口。

手册支持的内容模组及职业工作方块资料共 31 项已列入 `fabric.mod.json` 的 `recommends` 强烈推荐列表，包括机械动力、农夫乐事与附属、森罗系列、暮色森林、精妙背包、Macaw 系列，以及对应的 Croptopia / BetterNether / BetterEnd 主体。缺少推荐模组时手册隐藏对应路线，原有核心硬依赖仍由 `depends` 声明。开发目录 `run/mods` 已配置 55 个适用于 26.3 的模组，包含内容模组与所需前置。VS Code 构建修复、版本清单及验证说明见 [26.3 开发环境](docs/DEV_ENVIRONMENT_26_3.md)。

26.3 的兼容修复与验证命令见 [兼容说明](docs/COMPATIBILITY_26_3.md)。2026-12-06 的版本核对、更新范围与来源见 [依赖更新记录](docs/DEPENDENCIES_2026_12_06.md)；精妙背包的可选桥接曾通过 Fabric 维护分支 Backpacks 3.24.1.3 / Core 1.2.10.4 验证。当前开发目录使用 Backpacks 3.24.1.6 / Core 1.2.10.10，JEI 与背包主题适配已通过真实 Mixin 变换。

**构建与 CI/CD**：GitHub Actions 工作流（`.github/workflows/build.yml`）在 Ubuntu / Windows / macOS 三平台使用 JDK 25 自动构建，Linux 构建产物自动上传。

---

## 🏗️ 项目结构

```
src/                                       # 452 个 Java 源文件（main 273 / client 179）
├── main/java/top/csituka/youzaiworldcore/
│   ├── YouzaiworldCore.java              # 主入口
│   ├── account/                          # 账户认证（data/command/mixin/util 子包）
│   ├── api/                              # Api 网桥（ApiHttp 统一 HMAC 传输 + ApiServiceClient 账户/外观）
│   ├── block/ + entity/                  # 自定义方块与方块实体
│   ├── command/                          # 命令注册（Afk/Event/Function/Reload/TeleportAnchor/Update/Status）
│   ├── component/                        # 数据组件
│   ├── config/                           # 服务端外部设置（全局/个人/事件/各模块配置，17 个分节）
│   ├── data/                             # 传送锚点 SavedData
│   ├── dimensionalinventories/           # 维度池系统（含 WorldPoolTeleportPayload）
│   ├── enchantment/                      # 自定义附魔 ResourceKey 注册（ModEnchantments，12 个）
│   ├── enchlevellangpatch/               # 附魔等级语言补丁（api + impl）
│   ├── event/                            # 事件处理器（31 个：末地门/双开门/老吴贴贴/虚空杖/骨粉甘蔗/带电苦力怕/监守者/切石机/传送卷轴蓄力/生命汲取/风弹/熔炼/阳光修复/乐魂涡轮/幼年僵尸/唱片机循环/合成音效/Meme画作掉落/铁锭修铁砧/死亡音效 等）
│   ├── entity/seat/                      # 座椅实体系统
│   ├── invisibility/                     # 隐身系统
│   ├── item/                             # 物品、工具、创造标签页（1 个，内含 9 类分组）、预设（9 个）、隐形展示框
│   ├── luckperms/                        # LuckPerms 集成（LuckPermsHelper 统一鉴权）
│   ├── mail/                             # 邮件系统（Mail / MailManager / MailApiClient / MailSettings / MailPermissionHelper；数据在 Api 服务端）
│   ├── mana/                             # 魔力系统
│   ├── mixin/                            # Mixin（35 个，含子包 afk / babyzombie / chargedcreeper / craftsound / damagenumber / doubledoors / invisibility / jukebox / painting / pet / seat / skill / trialvault）
│   ├── network/                          # 网络数据包（Payload + ModPayloadTypes + ModNetworking）
│   ├── pet/                              # 宠物系统（config/command/event 子包 + PetGlobalState/PetEntry）
│   ├── placeholders/                     # Placeholder API 集成（32 个占位符）
│   ├── respawn/                          # 原地重生（InPlaceRespawnManager）
│   ├── screen/                           # 容器菜单
│   ├── skill/                            # 冒险等级 + 属性系统
│   ├── sound/                            # 自定义 SoundEvent（1 个：cloud_genshin）
│   ├── status/                           # 统计系统（StatsManager，77 项指标 + 命令）
│   ├── trialvault/                       # 试炼宝库无限领奖配置（TrialVaultConfig）
│   ├── update/                           # 更新检查（UpdateChecker 等 6 文件）
│   ├── util/                             # DebugLogger、TrinketHelper、BackupArchive 等工具
│   └── worldgen/                         # 世界生成（VillageStructureInjector 村庄结构注入）

├── client/java/top/csituka/youzaiworldcore/
│   ├── client/Client.java                # 客户端入口（注册高亮/边框/铁砧/邮件命令等）
│   ├── command/                          # 客户端命令（Invisibility / DoubleDoors / Pet / Mail 转发 + YzwcServerMirrorCommand 占位镜像）
│   ├── config/                           # 客户端外部设置（含 yzuiEnabled）+ ConfigIOManager（配置导入导出）+ PlatformDetector
│   ├── effect/                           # 传送 FOV 效果
│   ├── higherchat/                       # 聊天框位置优化（HUD 图标位置追踪）
│   ├── highlightitem/                    # 物品高亮（HighlightItemClient / HighLightCommands / Configurator / Colors / ItemComparator）
│   ├── itemborder/                       # 物品边框（ItemBorderClient / ItemBorderConfig / ItemBorderRenderer）
│   ├── anviluses/                        # 铁砧使用次数显示（AnvilUsesClient）
│   ├── client/accessor/                  # 渲染访问器（RenderCrownDuck、ConnectScreenCancelAccess）
│   ├── hud/                              # 魔力条 / 冒险等级 HUD / YZUI 物品栏·装备·状态效果·记分板·生命·饥饿·盔甲·氧气条 / 热键栏 / 工具信息覆盖
│   ├── skill/                            # 客户端冒险等级/属性数据（ClientAttributeData）
│   ├── update/                           # 更新检查客户端状态（ClientUpdateState）
│   ├── laowumeme/                        # 老吴贴贴客户端（Geo 模型/渲染/音效池）
│   ├── particle/                         # 粒子渲染（方块动画/物品闪光）
│   ├── pickup/                           # 拾取显示（item/XP 浮动提示 + 字幕捕获）
│   ├── mixin/client/                     # 客户端 Mixin（60 个：标题/选项/按钮/暂停/聊天/加载/座椅/渲染/拾取/附魔补丁/itemborder/YZUI 物品栏·血条·上下文栏·配方书/technocrown/AFK 输入/实验性警告跳过 等）
│   ├── network/                          # 客户端网络处理（ClientNetworking）
│   ├── renderer/                         # 方块/实体渲染器（含传送锚点 BER、飞行信标 BER、feature/TechnoCrownFeatureRenderer）
│   └── screen/                           # GUI 屏幕（MenuScreen、Login/Register/PasswordReset/AccountManagement、YzuInventoryScreen/YzuCreativeInventoryScreen、MailScreen/MailComposeScreen/MailSentScreen、element/widget/block 子包）

└── main/resources/
    ├── assets/youzaiworldcore/           # 纹理、模型、语言文件（10 种语言）、音效（4 个 .ogg：cloud_genshin + laowu2/qiliang/zhanhou）、画作纹理（12 张 Meme 画作）
    ├── data/                             # 成就、配方、战利品表、矿脉生成规则、维度（login_hall、youzai_world）、结构模板（36 座悠哉世界建筑、4 座云渡门、36 个装饰小结构、5 个村庄变体、4 个遗迹）、结构集、模板池、附魔（12 个 JSON）、新手教程函数（19 个）、jukebox_song（1 个）、trinkets 饰品槽
    └── fabric.mod.json                   # 模组元数据（声明 fabric-api / placeholder-api / modmenu / moogs_structures / trinkets_updated / geckolib / jei / mezz_config 为硬依赖）

.github/workflows/
└── build.yml                             # CI/CD 构建工作流
```

---

## 📦 配方清单

| 配方                                                          | 类型     | 描述                                         |
| ------------------------------------------------------------- | -------- | -------------------------------------------- |
| `flame_ingot_from_smelting_flame_ore` / `flame_ingot_from_blasting_flame_ore` | 烧炼 / 高炉 | 1 个烈焰矿 → 1 个烈焰锭 |
| `flame_staff` | 有序合成 | 3 个烈焰锭 + 2 根烈焰棒 → 1 把烈焰法杖 |
| `youzai/cloud_compass` | 有序合成 | 1 个指南针、4 个悠哉锭、4 片紫水晶碎片 |
| `youzai/homeward_stone` | 有序合成 | 4 块悠哉世界原岩和 1 株星铃花、月光蕨或暮堇兰 |
| `youzai/yunfu_lantern` | 有序合成 | 云浮居中，上下左右各放 1 块云块 → 4 盏云浮灯 |
| `youzai/yunfu_block` / `youzai/yunfu_from_block` | 有序合成 / 无序拆解 | 9 颗云浮 ↔ 1 块云浮块 |
| `youzai/` 其余配方 | 合成 / 切石 | [六套石材、三色瓦、四种木板与四种灯](doc/youzai-world.md) |
| `meteorite_ingot_from_blasting_meteorite` | 仅高炉 | 1 块陨石 → 1 个陨石锭，耗时 10 秒 |
| `meteorite_rod` | 有序合成 | 在工作台同一列从上到下放置紫水晶碎片、避雷针、磨制深板岩各 1 个，合成 1 根避陨针 |
| `meteorite_helmet` / `meteorite_chestplate` / `meteorite_leggings` / `meteorite_boots` | 有序合成 | 按原版护甲形状，依次消耗 5、8、7、4 个陨石锭 |
| `meteorite_sword` / `meteorite_pickaxe` / `meteorite_axe` / `meteorite_shovel` / `meteorite_hoe` | 有序合成 | 按原版剑和工具形状，用陨石锭和木棍合成 |
| `sky_star_staff` | 有序合成 | 1 颗下界之星 + 2 片紫水晶碎片 + 2 根末地烛 → 1 把天星法杖 |
| `yz_ingot_from_blasting_raw_yz`                               | 熔炼     | 悠哉原矿 → 悠哉锭                            |
| `yz_block_from_blasting_raw_yz_block`                         | 熔炼     | 原矿块 → 悠哉块                              |
| `yz_ingot_from_yz_block`                                      | 合成     | 悠哉块 → 9 悠哉锭                            |
| `yz_ingot_from_nuggets`                                       | 合成     | 9 悠哉粒 → 悠哉锭                            |
| `yz_block`                                                    | 合成     | 9 悠哉锭 → 悠哉块                            |
| `yz_nugget_from_ingot`                                        | 合成     | 悠哉锭 → 9 悠哉粒                            |
| `yz_pickaxe` / `yz_axe` / `yz_shovel` / `yz_hoe` / `yz_sword` | 合成     | 悠哉系列工具                                 |
| `decomposition_table`                                         | 合成     | 分解台                                       |
| `fly_beacon`                                                  | 合成     | 飞行信标                                     |
| `heart_of_guardianship`                                       | 合成     | 守护之心                                     |
| `void_staff`                                                  | 合成     | 凭虚法杖                                     |
| `invisible_item_frame`                                        | 无序合成 | 物品展示框 + 幻翼膜 → 隐形物品展示框         |
| `invisible_glow_item_frame`                                   | 无序合成 | 发光物品展示框 + 幻翼膜 → 隐形发光物品展示框 |
| `raw_yz_block` / `raw_yz_from_raw_yz_block`                   | 合成     | 原矿块转换                                   |
| `craftable_end_portal`                                        | 合成     | 末地传送门框 ×12（末影之眼 + 龙蛋 + 末地石） |

获得烈焰矿后，配方书会解锁两种烧炼配方。获得烈焰锭后，会解锁烈焰法杖配方。在工作台的上中、中左、中右各放 1 个烈焰锭，在正中和下中各放 1 根烈焰棒。

获得下界之星后，配方书会解锁天星法杖配方。在工作台右上角放下界之星，在它的左侧和下方各放 1 片紫水晶碎片，在正中和左下角各放 1 根末地烛。也可以左右镜像摆放。

> **变GAY法杖**和 **67 法杖**没有合成配方。悠哉世界的三处地表遗迹和三座地牢中，每个战利品箱有 0.1% 概率生成变 GAY 法杖，另有 0.1% 概率生成 67 法杖，同箱最多一把。也可在创造模式「悠哉世界 → 工具与武器」分组中找到，也可分别使用 `/give @s youzaiworldcore:gay_staff` 和 `/give @s youzaiworldcore:67_staff` 获取。

---

## 🌐 相关链接

- **官方网站**：[https://mcyzw.top](https://mcyzw.top)
- **GitHub 仓库**：[Youzai-World-Team/YouzaiWorldCore](https://github.com/Youzai-World-Team/YouzaiWorldCore)
- **问题反馈**：[Issues](https://github.com/Youzai-World-Team/YouzaiWorldCore/issues)

---

## 🤝 贡献者

**核心作者**：Maskviva, ress2338396, zxabinbina, Youzai World Team  
**贡献者**：byzzdemy, Fogg05, lucko, MDLC01, why

---

> **注意**：测试模组请在服务端进行，客户端单独运行无法正常工作。客户端命令（`/yzwc pet`、`/yzwc mail`、`/yzwc function *`、`/yzwc settings highlight_item`）需连入服务器后方可生效。
>
> 在客户端「界面外观」中应用「原版 UI」，模组自有界面保留主题，切页无动画。字体由「使用 OPPO Sans 字体」独立控制。

界面操作更新：主菜单底部提供宠物与路径点直达入口，地图底部按钮显示图标和文字，窄屏自动换行。冒险属性加点先预览消耗与收益，并等待服务端反馈；抗性达到 80% 时不再扣点。邮件在小窗口保留字号，列表与详情分开显示，正文与编辑表单支持滚动；「存草稿／恢复」按服务器和玩家在本机保存编辑内容。验证与游戏验收说明见 [YZUI 游戏内菜单](docs/YZUI_INGAME_MENU.md)。
