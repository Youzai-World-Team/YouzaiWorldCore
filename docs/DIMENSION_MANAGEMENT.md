# 动态维度管理

维度管理适用于本功能创建或导入的维度，使用 Minecraft 26.3 的原版 `ServerLevel`、生成器和存储格式。原版三大维度、其他模组维度和登录大厅不纳入管理。操作在服务器运行期间生效，配置在重启后恢复。

## 管理员指令

权限节点为 `youzaiworldcore.command.md`，未安装 LuckPerms 时回退到 OP 4。维度 ID 和模板 ID 必须显式包含命名空间。

客户端通过命令分流将 `md` 原样交给服务端，不依赖客户端占位镜像。此前第 5 字符报错的原因、修复和验证见 [命令分流说明](COMMAND_ROUTING.md)。

| 指令 | 用途 |
| --- | --- |
| `/yzwc md create <维度ID> <模板ID> random\|world_default\|<种子>` | 创建维度，接受原版数值或文字种子；`world_default` 使用当前存档种子 |
| `/yzwc md list` | 列出服务器全部维度，显示名称、模板、种子、绑定与在线人数 |
| `/yzwc md set <维度ID> nick <显示名称>` | 设置显示名称，同步用于指令、地图和相关界面 |
| `/yzwc md set <子维度ID> as_nether <父维度ID>` | 设置父维度的下界 |
| `/yzwc md set <子维度ID> as_end <父维度ID>` | 设置父维度的末地 |
| `/yzwc md unset <维度ID>` | 解除绑定，保留维度和数据 |
| `/yzwc md reset <维度ID> [reason=<备注>]` | 重置指定维度的区块、实体和 POI，保留配置和种子 |
| `/yzwc md delete <维度ID>` | 删除维度，存在绑定关系时要求先手动解绑 |
| `/yzwc md import <存档目录名称> <源维度ID> <目标维度ID> [importEntity]` | 导入外部存档中的指定维度 |

除 `nick` 外，修改操作在相关维度有在线玩家时均拒绝。`list` 为只读查询。导入目标 ID 已存在或正在导入时拒绝覆盖。

## 绑定与传送门

绑定只允许一层。子维度不能再拥有自己的子维度，也不能再绑定给其他父维度。父维度的下界和末地必须不同。已有绑定不会自动替换，错误提示指出当前绑定对象。对父维度执行 `unset` 一次解除全部子维度关系；对子维度执行则解除自身与父维度的关系。

维度池归属独立配置，绑定和解绑不修改池配置。跨池传送继续使用原有背包和状态切换流程。

任意生成模板都可作为下界或末地。下界往返固定采用父维度与下界 8:1 的坐标换算，传送门寻找、创建和实体姿态沿用原版。末地返回父维度内玩家的有效重生点，无有效重生点时返回父维度出生点；不消耗重生锚充能。未配置对应绑定时，传送门失效。这些规则同样适用于非玩家实体。

绑定下界后，父维度与下界子维度均可用打火石或火焰弹点亮原版黑曜石门框。服务端的 `BaseFireDimensionMixin` 让原版点火检查识别实际绑定关系，门框尺寸、轴向与完整性仍按原版检查。解绑后新门框不能点亮；现有门也不能继续传送。其他模组维度及原版维度使用原有点火行为。

末地模板，以及其他模板被绑定为末地时，自动生成返回传送门。高度依据实际地表确定，虚空地形提供必要支撑。本期不启动末影龙战斗。

## 模板配置

全局配置位置为 `yzwc/server/config/global_settings.json` 的 `dimension_management_module.template`。`name` 是模板显示名称，`namespace` 必须是 `[命名空间, 模板路径]` 两项数组，`context` 为原版包含 `type` 和 `generator` 的维度 JSON。内联 `type` 与已注册维度类型均可使用。非法模板拒绝创建并报告原因。

```json
{
  "dimension_management_module": {
    "template": [
      {
        "name": "我的主世界",
        "namespace": ["example", "overworld"],
        "context": {
          "type": "minecraft:overworld",
          "generator": {
            "type": "minecraft:noise",
            "settings": "minecraft:overworld",
            "biome_source": {
              "type": "minecraft:multi_noise",
              "preset": "minecraft:overworld"
            }
          }
        }
      }
    ]
  }
}
```

修改模板配置后用 `/yzwc reload` 读取。模板只影响随后创建的维度，不改变已有维度的生成参数或种子。

| 模板 ID | 效果 |
| --- | --- |
| `youzaiworldcore:void` | 虚空，仅在出生位置 Y=0 生成一格基岩 |
| `minecraft:grass_flat` | 原版超平坦 |
| `minecraft:overworld` | 原版主世界地形 |
| `youzaiworldcore:nether` | 原版下界地形 |
| `youzaiworldcore:end` | 原版末地地形，无末影龙战斗 |
| `youzaiworldcore:glass_flat` | Y=0 白色染色玻璃超平坦 |
| `youzaiworldcore:water_flat` | Y=0 基岩，Y=1～5 水 |

## 导入、持久化与备份

源存档是 `<服务端根目录>/import_saves/<存档目录名称>/` 下包含 `level.dat` 的存档文件夹。导入只处理指定源维度，不复制绑定关系或导入子维度。`importEntity` 默认 `false`，为 `true` 时保留实体；箱子等方块实体和内容在两种情况下都保留。

目录名称包含中文或空格时使用双引号，例如 `/yzwc md import "外部存档" minecraft:overworld example:imported false`。

源存档始终保留，正在使用的源存档拒绝导入。文件复制及原版旧存档升级在世界临时目录中进行，完成校验后才提交并加载目标维度；原版不支持的新版本降级被拒绝。目录穿越和符号链接不被接受。

导入前检查区块、实体和 POI 区域文件。导入实体时，实体区块坐标、实体类型及乘客类型必须合法且已安装，避免原版加载器静默丢弃实体；不导入实体时无需安装对应实体模组。失败不会注册目标维度或改变源文件，提交时若目标目录已被占用则拒绝覆盖。

维度定义保存在 `<world>/data/yzwc/data/dimension_management_module/data.json`；地形、实体、POI 等使用原版 `dimensions/<命名空间>/<维度路径>/`。删除和重置先关闭并刷新原版存储，再通过临时目录完成事务，失败时恢复原数据。

不提供 `md export` 或独立维度备份。维度定义及模板随已有模组全局备份保存，区块、实体和 POI 不进入该备份，应使用服务器原有的存档备份方式。

## 验证

`python3 -B tools/verify_dimension_management.py` 检查真实客户端 Mixin、名称同步及数据包边界，并在隔离的 Fabric 服务端运行创建、导入、玩家传送和重启四个阶段。覆盖全部内置模板、独立种子、绑定约束、传送比例、末地返回、在线玩家限制、重置删除、实体筛选、箱子保留、源文件 SHA-256 不变、损坏导入拒绝、目标占用保护和旧存档原版升级。

玩家阶段使用真实 `ServerPlayer`、原版传送方法和捕获连接，验证八次维度往返、跨池背包及游戏模式、有效与失效重生点、实际重生包（含内联类型）编解码。验证类及共享 Mixin 服务位于 `src/verification/java/yzui/audit/`，纳入独立 `verification` 源集，包含客户端依赖，不进入发行 JAR。

2026-12-19 复测：上述四阶段及客户端检查全部通过；`python3 -B tools/verify_dimension_pools.py --timeout 180` 的切池、重启、损坏计分板和宠物备份还原四阶段全部通过；Eclipse 源码检查 1014 个文件，0 错误、0 警告。使用已解析依赖和临时存档，未运行整包 Gradle 构建，未做真人客户端联机或 GUI 手测。

2026-12-19 日志修复补充：验证现在使用真实打火石和火焰弹点火，覆盖两个门框轴向、父子维度、未绑定维度、解绑、损坏门框及原版维度。管理员创建、名称修改、列表、绑定、重置、解绑和删除回复均经过原版 `system_chat` 编解码，包含完整的大数种子。故障原因和后台重试修复见 [运行日志修复](RUNTIME_LOG_FIXES.md)。
