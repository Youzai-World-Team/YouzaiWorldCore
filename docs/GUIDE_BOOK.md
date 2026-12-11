# 游玩指引手册

本模块依据《游玩指引手册模块需求文档》开发。功能框架与首批指导数据均已实现：数据包重载、服务端条件与奖励、世界持久化、管理指令、网络同步、YZUI 手册、默认 L 按键和可调整布局的 HUD。模组内置 **29 条路线、394 个节点**，不依赖服务端额外安装任务框架。

## 已确认的产品规则

1. **混合组织路线**：原版拓展模组在适合的阶段接入原版主线；有独立玩法体系的模组各自拥有主线。允许跨路线连接、分支汇合与多前置依赖。
2. **提前达成条件**：记录尚未解锁节点的条件达成情况，节点解锁后自动检查并完成。条件记录与节点完成状态分别存储。
3. **奖励开关语义**：`/yzwc guide_book set reward … true` 表示允许发放，`false` 表示禁止发放。允许发放与已发放历史分别存储，重新开启奖励不能自动清除防重复发放记录。
4. **农夫乐事范围**：纳入首批。需求方已补充农夫乐事与 6 个附属模组的 JAR，路线依据实际模组 ID、依赖声明、配方、进度资源和物品模型编写。
5. **奖励禁用范围**：只禁止手动奖励，自动经验照常发放。
6. **重置规则**：`reset` 清除完成状态、条件及发放历史，重新检查当前条件，允许再次完成和获得奖励。保留管理员配置的手动奖励开关。普通取消完成和 `undo` 保留实际已发放记录。
7. **撤销范围**：撤销该管理员执行的上一条管理指令，恢复该指令影响的全部玩家，只能一次；不同管理员的记录互不影响。读取状态和条件事件不创建管理撤销记录，数据包重载或服务端停止后清除记录。
8. **HUD 选择**：默认自动推荐，并允许在手册中手动追踪；全局未领取奖励提醒和节点自身红点分别显示。

经验自动发放，物品、原版等级和限时效果手动领取。普通取消完成不追回已发放奖励，也不能再次发放。经验不出现在手动奖励预览中。

## 已实现的基础层

生产代码位于 `src/main/java/top/csituka/youzaiworldcore/guidebook/`，不依赖客户端类。

- `GuideRequirements`：不可变的分组前置条件，组间全部满足、组内满足任一项；无前置节点使用空列表。该结构沿用原版进度要求的分组表达方式，但根节点的无前置条件判定为允许开始。
- `GuideGraph`：加载依赖关系快照，拒绝悬空引用、自连接和循环依赖，提供稳定拓扑顺序、子节点连线、解锁判断与管理员递归处理顺序。
- `completionOrder`：目标节点及全部父节点，父节点优先，共同祖先只出现一次。按需求，管理员强制完成会包含任选分支中的全部父节点。
- `invalidationOrder`：目标节点及全部子节点，子节点优先，不影响旁支或独立主线。使用显式队列避免深链导致调用栈溢出。

以下只是分组语义示意，不是首批必须采用的路线内容或已经确定的数据包文件格式：

```json
{
  "同时需要烈焰粉与末影珍珠": [["blaze_powder"], ["ender_pearl"]],
  "岩浆池或传送门遗迹任选其一": [["lava_pool", "ruined_portal"]]
}
```

图计算不修改玩家数据，也不发放奖励。服务端状态层使用这些处理顺序，保证管理员操作、节点自然完成与奖励历史采用一致规则。

## 框架接口与交互

- `GuideDefinitions` 通过 Fabric `ResourceLoader` 加载原版数据包定义，准备阶段校验引用与环，成功后发布完整快照。更新数据使用 Minecraft `/reload`。
- `GuidePlayerProgress` 保存节点状态、提前条件和观察基线。普通取消完成后的首次轮询只建立基线，等待新的变化；拾取、物品栏更新和合成事件会及时记录，避免短暂持物被后续合成消耗后漏记。
- `GuideConditions.register` 可注册 Java 专用条件及参数校验，`GuideConditions.trigger` 可从服务端事件或 Mixin 提交事件。默认支持持物、原版进度、维度、生物群系、结构、统计、原版谓词、事件和手动条件。
- 通用 Mixin 记录原版及模组进度完成、合成结果槽、成功拾取和原版物品栏更新。没有创建新的原版进度；节点自身完成不触发原版通知或广播。
- `GuideBookManager` 执行权威检查和保存。经验按批次自动发放；手动奖励先校验全部物品及背包容量，再登记领取并发放，背包不足不消耗资格。手动领取支持物品组件、等级和限时效果。
- 手册复用原版进度按键，默认 `L`，可以在控制设置中修改。树图支持拖动、滚轮缩放、搜索、节点详情和追踪；其余原版与数据包进度放在独立位置。客户端接收完整分片后才更新界面。
- 配方引用打开 JEI 的实际物品焦点及制作途径，工作方块使用现有 JEI/YZUI 适配。Wiki 链接使用 Minecraft 的链接确认界面；图片在有界内存缓存中异步加载，离开服务器释放纹理。

玩家数据格式版本为 1，通过现有 `JsonFileStore` 原子写入。坏数据按项目规范隔离为 `.error`、重建默认文件并抛出错误。取消与撤销不追回物品、等级、效果或经验。

### 数据包定义

路线文件：`data/<namespace>/guide_book/route/<path>.json`，包含 `title`、可选 `description`、`order` 和 `required_mods`。缺少相关模组时该路线不加载。

节点文件：`data/<namespace>/guide_book/node/<path>.json`。内部 ID 取命名空间与文件路径，不写 `.json`，例如 `youzaiworldcore:vanilla/first_steps`。可选 `id` 必须与路径一致。

| 字段 | 格式与含义 |
| --- | --- |
| `route` | 所属路线完整 ID |
| `title` / `description` | 原版文本组件，支持字符串简写 |
| `icon` | 原版物品格式，例如 `{"id":"minecraft:book"}`，可含物品组件 |
| `parents` | 组间 AND、组内 OR 的前置 ID 列表，空列表表示根节点 |
| `criteria` | 条件名称对应参数对象，每个对象有 `type`；可含玩家可读的 `title` |
| `requirements` | 条件名称分组，省略时要求全部条件满足 |
| `experience` | 自动原版经验点数，默认 5，必须为正整数 |
| `rewards` | 手动奖励数组：`item`（id/count/components）、`levels`（amount）、`effect`（id/duration/amplifier）；duration 单位为 tick |
| `references` | `recipe`（item）、`wiki` 或 `image`（HTTPS url），可含 title |
| `order` / `main` | 排序及主线标记 |

手动条件可通过原版函数提交：`yzwc guide_book criterion <玩家选择器> <节点ID> <条件名称>`。函数保留服务器来源并通过选择器选择玩家即可使用，例如 `yzwc guide_book criterion @a[tag=ready] youzaiworldcore:custom ready`。管理分支权限为 `youzaiworldcore.command.guide_book.admin`，缺少 LuckPerms 时采用项目现有原版管理员权限回退。

轮询条件参数：`inventory` 使用 `item` 或 `tag` 及可选 `count`；`advancement`、`dimension`、`biome`、`structure`、`predicate` 使用 `id`；`statistic` 使用 `stat`（统计类型）、`value`（统计对象）及 `count`；`event` 使用 `event` 与可选 `subject`；`manual` 由函数或 Java 接口提交。以上类型均使用 `minecraft:` 命名空间。

### 管理指令

| 指令（均在 `/yzwc guide_book` 后） | 功能 |
| --- | --- |
| 无参数 | 查看本人完成数和未领取奖励数，所有玩家可用 |
| `reset all` / `reset only <玩家>` | 重置全部已知玩家 / 指定玩家，清除发放历史 |
| `view node <节点ID>` | 查看节点完整定义 |
| `view player <玩家> [节点ID]` | 查看玩家整体 / 指定节点状态 |
| `set all <节点ID> true\|false` / `set only <玩家> <节点ID> true\|false` | 强制完成目标及全部父节点 / 取消目标及全部子节点 |
| `set reward all <节点ID> true\|false` / `set reward only <玩家> <节点ID> true\|false` | 允许 / 禁止手动奖励，不影响自动经验 |
| `undo` | 撤销本人上一条修改指令，恢复全部受影响玩家，限一次 |
| `criterion <玩家选择器> <节点ID> <条件名>` | 为函数和专用逻辑提交条件 |

除无参数查询外均要求管理权限。玩家参数支持在线名称、已知离线名称或 UUID；`all` 包括已知离线记录。`set true` 发放自动经验并开放手动领取，仍服从奖励开关及防重复历史。`reset` 后现有原版进度等条件可以立即重新满足。

## 首批路线与资料依据

正式数据位于 [`src/main/resources/data/youzaiworldcore/guide_book/`](../src/main/resources/data/youzaiworldcore/guide_book/)，逐路线数量及模组版本见 [覆盖清单](GUIDE_BOOK_COVERAGE.json)。

| 内容 | 路线数 | 节点数 |
| --- | --- | --- |
| 原版生存、探索与拓展 | 1 | 107 |
| 机械动力 | 1 | 82 |
| 暮色森林 | 1 | 39 |
| 农夫乐事 | 1 | 18 |
| 森罗物语、森罗下界、森罗末地 | 3 | 56 |
| 精妙背包 | 1 | 18 |
| Macaw 建筑、装饰与木材联动 | 14 | 36 |
| 乐事附属、森罗联动与合金拓展 | 7 | 38 |

各路线的当前覆盖如下。建筑类选择代表物品教学，同系列其他材质与颜色通过 JEI 继续查阅。

| 路线 | 节点数 | 指导内容 |
| --- | --- | --- |
| 生存主线与原版拓展 | 107 | 手册、移动、采木、工作台、工具与装备、农耕、探索、下界、末地、附魔和信标 |
| 机械动力 | 82 | 安山合金、基础动力与传动、加工、黄铜、精密机构、物流、工厂和列车 |
| 暮色森林 | 39 | 入口、地图、装备、首领分支、高地汇合及额外结构地标 |
| 农夫乐事 | 18 | 刀与砧板、稻米和番茄、稻草、堆肥与沃土、烹饪锅、煎锅和盛宴 |
| 森罗物语 | 32 | 农耕、稻米、菜刀、石磨、油、炒锅、蒸笼、汤锅和中式料理 |
| 森罗下界 | 16 | 下界作物、疣猪食材、原始砍刀、熔岩烹饪、凋灵食材和进阶料理 |
| 森罗末地 | 8 | 末地薄荷、龙尘、蛋壳、梦境食材、虚空海螺及其料理 |
| 精妙背包 | 18 | 基础与五级材质升级，以及拾取、筛选、磁铁、喂食、加工、补货等十二种升级 |
| 文化乐事 | 6 | 盐、发酵容器、酸、奶酪、腌菜和发酵饮品 |
| 乡野乐事 | 17 | 棉花与线、彩椒、咖啡种植烘焙、油、面糊、煎饼和糖浆 |
| 陈列乐事 | 2 | 餐盘与小餐盘，餐食陈列和共享餐桌 |
| 森罗联动 | 2 | 联动作物与农夫乐事、森罗两种厨房的交汇 |
| 作物乐事 | 3 | 已有联动配方中的卷心菜种子、洋葱和稻米，不包含未提供的 Croptopia 主体完整路线 |
| 下界乐事 | 4 | 火盆、子弹椒、热狗和下界汉堡 |
| 合金拓展 | 4 | 锻炉、青铜、青铜工具和钢材 |
| Macaw 家具 | 4 | 桌椅、厨房柜与书架 |
| Macaw 桥梁 | 2 | 木材桥梁的制作、放置和连接 |
| Macaw 门 | 3 | 不同风格入口与门的选择 |
| Macaw 围栏 | 3 | 庭院围栏的风格与连接 |
| Macaw 照明 | 1 | 代表灯具与室内照明布置 |
| Macaw 屋顶 | 4 | 屋顶、屋脊、阁楼造型与屋顶工具 |
| Macaw 楼梯 | 3 | 阳台及不同楼梯造型 |
| Macaw 活板门 | 2 | 活板门风格与装饰放置 |
| Macaw 窗户 | 3 | 不同窗型与室内采光 |
| Macaw 道路 | 1 | 代表道路铺装与建筑连接 |
| Macaw 节日 | 3 | 节日装饰与场景布置 |
| Macaw 绘画 | 1 | 新画作、墙面空间和画幅 |
| Macaw 下界木材联动 | 3 | BetterNether 木材与所需 Macaw 建筑组件的配方联动 |
| Macaw 末地木材联动 | 3 | BetterEnd 木材与所需 Macaw 建筑组件的配方联动 |

原版路线从打开手册、移动、采木和工作台开始，接入工具、农耕、下界、末地及独立拓展。传送门路线支持岩浆、遗迹、黑曜石任选；末影之眼同时需要珍珠和烈焰粉。机械动力包含基础传动、加工、黄铜、物流与列车；暮色森林包含首领分支及高地汇合，并补充实际结构地标。

所有节点提供指导文字与完成条件，配方引用依据实际输出生成。自动经验通常为 5 或 8 点，少量节点提供面包、一级原版等级或短时夜视等奖励。

`required_mods` 控制条件路线：缺少 Croptopia 时隐藏作物乐事；缺少 BetterNether / BetterEnd 及所需 Macaw 组件时隐藏对应木材联动。跨路线前置所需模组必须同时声明，避免可见节点引用隐藏路线。内置数据可由原版数据包按相同路径覆盖或新增，用 `/reload` 生效；非法依赖和条件会明确报错。

已检查需求方提供的 `/home/zxabinbina/下载/mods` 内 30 个 JAR 的 `fabric.mod.json`、内嵌 JAR 声明及资源目录。

| 内容 | 已核实的模组 ID | 接入依据 |
| --- | --- | --- |
| 机械动力飞跃版 | `create` | 实际 JAR 为 Create Fly；分析原有进度、配方与玩法接口 |
| 森罗系列 | `kaleidoscope_cookery`、`kaleidoscope_nether`、`kaleidoscope_end` | 分析烹饪、下界、末地扩展及前置关系 |
| 暮色森林 | `twilightforest` | 分析维度入口、阶段进度与首领顺序 |
| 精妙背包 | `sophisticatedbackpacks` | 使用实际版本的背包与升级资源；`sophisticatedcore` 为框架依赖 |
| Macaw 系列 | `mcwfurnitures`、`mcwbridges`、`mcwdoors`、`mcwfences`、`mcwlights`、`mcwroofs`、`mcwstairs`、`mcwtrpdoors`、`mcwwindows`、`mcwpaths`、`mcwpaintings`、`mcwholidays`、`mcwbetters` | 按实际内容整理建筑装饰分支，不能从文件名推断注册 ID |
| 合金拓展 | `alloyed` | 评估材料与原版、机械动力路线的连接 |
| JEI 与工作方块资料 | `jei`、`justenoughprofessions` | 核验实际提供的配方展示和职业工作方块能力 |
| 农夫乐事 | `farmersdelight` | 实际版本为 `26.3-3.6.31+refabricated`，分析烹饪锅、砧板与食物机制 |
| 农夫乐事附属 | `croptopiadelight`、`culturaldelights`、`displaydelight`、`mynethersdelight`、`rusticdelight` | 分析作物、食物展示、下界烹饪与生活拓展；按实际玩法接入分支 |
| 森罗联动附属 | `kaleidoscope_compat` | 分析与农夫乐事的交叉配方和机制 |

结构地标依据 JAR 中实际存在的结构定义，现有内容包含暮色森林的迷宫、空心树、矿山、蘑菇高塔和最终城堡。`croptopiadelight` 的主体依赖 `croptopia` 当前未提供，因此该条件路线只使用附属中已有的联动配方证据，不推断主体的完整玩法。

森罗联动的 `resourcepacks/unite_farmersdelight` 是内置数据包名称，覆盖的进度仍使用 `farmersdelight:*` ID。菜刀物品为 `kaleidoscope_cookery:iron_kitchen_knife`，对应进度为 `kaleidoscope_cookery:iron_knife`。

正式路线根据实际 JAR 的物品模型、配方、原版进度定义、中文文案及实现接口编写。原版拓展接入生存阶段；机械动力和暮色森林保留独立玩法主线；复杂分支在合适阶段汇合。

玩家数据按现有项目规范通过 `ModPaths.worldData` 保存，位于 `<world>/data/yzwc/data/guide_book_module/`。客户端 HUD 布局接入现有 `YzHudComponent`、`YzHudSettings` 与 `YzHudLayout`。

## 当前验证记录

2026-12-11 完成首次验证，2026-12-11 至 12 再次执行全部检查，并补充客户端缓存与真实 Mixin 变换验证：

```bash
python3 -B tools/verify_guide_book.py
python3 -B tools/verify_guide_book_runtime.py
python3 -B tools/verify_guide_book_server.py
python3 -B tools/verify_guide_book_sources.py
```

基础检查：32 项依赖图、63 项玩家状态与撤销、19 项分片检查。覆盖独立路线、任选前置、多前置汇合、父子递归、防重复奖励、明确重置、观察基线、不可变快照、一万节点深链和 UTF-16 代理对分片边界。

真实依赖检查：33 个生产及接入源文件隔离编译，25 项节点定义和网络 Codec 检查，包括富文本、参数拒绝、真实 Netty 编解码、中文/表情往返和真实 Gson 持久化。生产解析器校验全部 29 条路线、394 个节点和完整依赖图，定义同步为 323,984 个字符，在分片限制内；Mixin 登记与十种语言键通过检查。

客户端补充检查：14 项自动推荐、提前条件、手动追踪、失效追踪回退、待领取提醒、奖励禁用及完成反馈检查通过。实际 Mixin 变换覆盖 Minecraft 按键、原版 HUD、原版进度、合成结果槽、物品栏进度触发和成功拾取六个目标，六个注入全部合并，并确认按键和指引 HUD 的实际调用入口。

隔离 Fabric 26.3 服务端：首次运行 36 项、重启 4 项通过；坏数据隔离、默认重建及异常抛出通过。覆盖普通玩家根指令及越权拒绝、MCFUNCTION、原版进度 Mixin、结果槽快捷合成、在线和离线目标、一次撤销、三类手动奖励、背包不足、经验防重、重置和重启保存。实际内置数据加载成功，缺少 Create 时隐藏其路线。

实际 JAR 来源核对：1,605 项检查通过，覆盖物品图标、持物与合成条件、物品奖励、配方输出、进度、结构，以及跨路线所需模组声明和覆盖清单。模组物品拥有资源证据；完整整合包中的运行注册仍需游戏验收。

按需求方再次要求全面验证，补充整包 Gradle 构建：`compileJava`、`compileClientJava`、`compileTestJava`、资源处理、AccessWidener 校验及 JAR 打包均通过。Wrapper 指定的 Gradle 9.9.3 因下载目录独占锁等待 120 秒超时，随后使用本机缓存的 Gradle 9.9.4 执行 `build --offline --no-daemon --console=plain` 成功，未修改 Wrapper 配置。Gradle 的 `test` 为 `NO-SOURCE`，行为验证由上述独立工具执行。

构建产物 `build/libs/YouzaiWorldCore-5.17.8-indev.jar` 已逐文件核对：29 条路线、394 个节点与源数据一致；生产类、网络包、六个 Mixin 和十种语言均已打包，未包含测试入口。全部 486 个新增或修改文件通过格式、JSON 重复键和 Python 语法检查。

工具使用本地 JDK 25 与项目指定的 Minecraft/Fabric 依赖。服务端测试使用临时世界和受控网络连接，仅替换既有登录认证边界，手册与奖励执行真实代码。当前环境没有图形显示服务，因此未做实际客户端截图或完整模组整合包的交互验收；客户端缓存逻辑与真实字节码注入已经验证。
