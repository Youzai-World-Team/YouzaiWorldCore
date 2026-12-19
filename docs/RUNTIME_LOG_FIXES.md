# 2026-12-19 运行日志修复

依据 `run/logs/latest.log` 及两端模组日志，修复以下本模组问题：

| 问题 | 原因与修复 |
| --- | --- |
| 绑定下界后门框无法点亮 | 原版 `BaseFireBlock.inPortalDimension` 只接受主世界和原版下界。服务端新增 `BaseFireDimensionMixin`，按父维度的下界绑定或下界子维度的父关系开放点火，门框检查和填充沿用原版。 |
| 维度指令回复出现「无法发送聊天消息」 | 回复将 `Identifier` 直接放进翻译参数，原版 `system_chat` 编码拒绝该类型。统一使用 `Component.translatableEscape`，保留嵌套组件、原始 ID、数值及完整种子。 |
| API 关闭时统计警告持续刷屏 | 月度待上传批次每 tick 发起一次重试，本次日志记录了 6462 次尝试。关闭 API 时暂停上传并保留本地批次；启用后的自动尝试至少间隔 1200 tick，后台手动上传可即时重试。待上传期间仍定期刷新和保存本地统计。 |
| API 关闭时邮件启动、清理及未读数请求失败 | 后台入口先检查网桥状态，关闭时暂停请求；启用后沿原有启动、周期和登录流程处理。 |
| 珍珠预设无法生成合法物品 | 绿色潜影盒中的每组末影珍珠为 64 个，超过原版上限 16。改为读取物品默认最大堆叠数量。 |
| 高亮颜色命令存在 `custom` 参数歧义 | 原来的字符串参数也接受 `custom`。预设颜色参数现在只接受五种枚举名，提供补全并保留大小写兼容，RGBA 分支继续使用 `custom`。 |

## 验证方式

`python3 -B tools/verify_dimension_management.py` 在临时存档中运行真实 Fabric 服务端，覆盖维度生命周期、点火、玩家往返和原版聊天包。创建阶段还验证珍珠潜影盒的物品网络编解码，以及 API 关闭时保留月度批次、明确拒绝手动上传、暂停邮件后台请求；通过无密钥的本机失败验证重试间隔，不访问公网。

`python3 -B tools/verify_command_routing.py` 检查真实 Fabric 执行器及 Mixin，增加实际高亮命令树无歧义、预设与自定义颜色解析、非法本机参数保留的检查，共 64 项断言。

源码检查使用 `python3 -B tools/verify_java_types.py --warnings --project-only --fail-on-warnings` 与 `python3 -B tools/verify_java_warnings.py`。不运行整包 Gradle 构建，不改写开发存档，未做真人客户端联机或 GUI 手测。

## 日志中的其他告警

开发客户端使用 Fabric 的开发账号，日志中的 Mojang 用户属性 HTTP 401 和 Realms JWT 认证错误由该账号产生。第三方模组另有声音、贴图缺失及重复精灵警告；短草掉落表引用不适用的 `last_damage_player` 参数，当前仓库中没有该条件的定义。本次未修改这些第三方资源或认证设置。

更新后的模组需构建并重启相应端后生效。维度绑定仍持久化，现有门框可重新点火。
