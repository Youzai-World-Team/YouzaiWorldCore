# 暮色森林传送门绑定

在动态维度管理中新增暮色森林关系，支持服务器运行时设置和重启恢复。需要安装 Minecraft 26.3 的暮色森林模组；本次核验版本为 `twilightforest.re26-26.3-4.8.4219-fabric.jar`。客户端也需安装暮色模组，以使用其方块、画面和网络协议。

## 指令与规则

```text
/yzwc md set example:forest as_twilight_forest example:main
/yzwc md list
/yzwc md unset example:forest
```

第一条将 `example:forest` 设为 `example:main` 的暮色森林子维度。两者均须是本功能创建或导入的受管理维度；原版维度及原有 `twilightforest:twilight_forest` 不纳入管理。权限复用 `youzaiworldcore.command.md`，无 LuckPerms 时要求 OP 4。

- 父维度的暮色传送门进入对应子维度，子维度的门返回父维度。任意生成模板都可以作为子维度；绑定保持现有生成器。如果需要暮色地形，应先导入相应维度或配置暮色生成模板。
- 沿用暮色的水池、边缘、装饰、激活材料、玩家权限、进门要求、冷却及安全落点检查。首次进入时由原生传送器寻找或创建目标门，绑定操作本身不强制生成水池。
- 坐标使用两端 `DimensionType.getTeleportationScale` 换算；备用建门路径也按同一比例处理。两个默认主世界类型为 1:1，使用其他维度类型时采用该类型的比例。
- 下界、末地、暮色森林三个子维度必须不同；仍只允许一层绑定，不覆盖已有关系。相关维度有在线玩家时拒绝修改；绑定不改变维度池归属。
- 对父维度 `unset` 一次解除全部三种关系；对子维度则解除它与父维度的关系。解绑后已有暮色门不能继续传送；未绑定的受管理维度不能激活暮色门，不消耗材料。
- 未安装暮色时拒绝新增暮色绑定。配置中的关系保留；兼容 Mixin 使用可选目标。非受管理维度继续使用暮色自己的原点和目的地规则。

`md list` 增加暮色森林列。关系保存在父维度的 `twilight_forest` 字段，子维度使用 `kind: TWILIGHT_FOREST` 和原有 `parent` 字段；重置保留关系，删除前要求解绑。旧数据未包含该字段时读取为空，不改变旧下界与末地关系。

## Mixin 接入

| 注入 | 实际目标与用途 |
| --- | --- |
| `TwilightPortalActivationMixin` | `ProgressionEvents.checkForPortalCreation`：按受管理维度的绑定决定检测范围，沿用原生玩家及材料检查 |
| `TwilightPortalDimensionMixin` | `TFPortalBlock.tryToCreatePortal` 与 `getPortalDestination`：拒绝未绑定激活，接入双向目的地 |
| `TwilightTeleporterAccessor` | 静态 `@Invoker` 调用真实 `TFTeleporter.createTransition`，沿用寻找和创建门的实现 |
| `TwilightTeleporterScaleMixin` | `TFTeleporter.getHorizontalScale`：修正备用建门路径中的固定原版暮色维度比例 |

四项均通过字符串目标、`@Pseudo`、`remap = false` 接入，不引入暮色编译期硬依赖，也不改写暮色配置文件。

## 验证

```bash
python3 -B tools/verify_twilight_portals.py
python3 -B tools/verify_dimension_management.py
python3 -B tools/verify_java_warnings.py
```

`verify_twilight_portals.py` 在临时存档中加载实际暮色 JAR 及内嵌前置，由真实 Fabric 完成 Mixin 变换。覆盖模组缺失、原生玩家检测激活、原生水池填充、材料消耗、玩家及非玩家往返、跨池背包和模式、在线限制、解绑、重置、删除保护、重启恢复及首次目标建门。

2026-12-19 验证：缺失场景 4 项、安装场景 33 项、重启及首次目标建门 5 项断言通过；原有动态维度创建、导入、玩家及重启四阶段全部通过。1052 个 Java 文件的 Eclipse 检查为 0 错误、0 警告，警告探针及 72 项行为断言通过。使用临时存档和已解析依赖，未运行整包 Gradle 构建，未做真人联机或 GUI 手测。
