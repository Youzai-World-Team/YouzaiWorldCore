# 动态维度管理

维度管理适用于本功能创建或导入的维度，使用 Minecraft 26.3 的原版 `ServerLevel`、生成器和存储格式。原版三大维度、其他模组维度和登录大厅不纳入管理。操作在服务器运行期间生效，配置在重启后恢复。

## 管理员指令

权限节点为 `youzaiworldcore.command.md`，未安装 LuckPerms 时回退到 OP 4。维度 ID 和模板 ID 必须显式包含命名空间。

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

维度定义保存在 `<world>/data/yzwc/data/dimension_management_module/data.json`；地形、实体、POI 等使用原版 `dimensions/<命名空间>/<维度路径>/`。删除和重置先关闭并刷新原版存储，再通过临时目录完成事务，失败时恢复原数据。

不提供 `md export` 或独立维度备份。维度定义及模板随已有模组全局备份保存，区块、实体和 POI 不进入该备份，应使用服务器原有的存档备份方式。

## 验证

`python3 -B tools/verify_dimension_management.py` 在隔离的 Fabric 服务端运行创建、导入和重启三个阶段，覆盖全部内置模板、独立种子、绑定约束、传送比例、末地返回、在线玩家限制、重置删除、实体筛选、箱子保留和旧存档原版升级。使用 IDE 已解析依赖，不运行整包 Gradle 构建，不修改开发存档。
