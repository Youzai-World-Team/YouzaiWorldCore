# 聊天保护与 Mojang 遥测

本模块参考 No Chat Reports（Aizistral，Minecraft 26.3 v2.21.3，WTFPL v2），在 YouzaiWorldCore 内实现，无需另装 No Chat Reports 或 Cloth Config。功能默认开启，主要用于客户端和服务端均安装 YouzaiWorldCore 的悠哉服务器。

## 聊天签名与消息

客户端固定使用无签名聊天，不提供允许签名的模式或按服务器保存的例外。签名密钥管理器返回空实现；最终发送入口再次去除普通聊天与聊天命令的签名，并阻止聊天公钥会话更新发送。

服务端在原版解码前去除普通聊天和聊天命令参数签名，忽略聊天公钥更新。保护开启时，`enforce-secure-profile` 的运行期结果为关闭，不修改 `server.properties`。发送前再次去签名，消除服务端日志的未验证标记。

消息继续使用玩家聊天包。正文、原版过滤结果、等级与称号、资料悬停、频道及私信收件范围沿用原有处理。`PlayerChatMessage.removeSignature()` 创建的新对象复制自定义参数和归档 ID，同一事件面向不同收件人发送时保持一致。

去除聊天签名不删除服务器日志、本次连接历史或服务器 Api 聊天归档，不修改 Api 的 HMAC 签名。归档仍由独立配置和权限管理。

## 两端能力要求

两端默认要求对端提供兼容的聊天保护。连接后，服务端发送 `youzaiworldcore:chat_privacy_v1` 能力挑战；客户端回复协议版本、本次连接的随机令牌及保护开关。

- 服务端要求客户端保护时，无协议支持、保护关闭、不兼容协议或超时未回复的客户端会被断开。
- 客户端要求服务端保护时，无协议支持、保护关闭、不兼容协议或超时未回复的服务端会被断开。
- 回复只对当前玩家、当前连接和当前挑战有效，旧连接不影响新的连接。
- 客户端等待能力声明的超时为 200 tick；服务端超时默认 10 秒，可配置为 1–60 秒。

握手表示对端声明支持本协议和保护设置，不承担账户认证，也不证明任意修改过的对端软件确实执行去签名。账户验证和权限检查继续独立执行。

本模块没有玩家消息转系统消息、安全状态图标、Realms 特殊策略或聊天加密。客户端不会为了进入外部强制签名服务器而自动允许签名。

## 界面与遥测

聊天保护开启时，隐藏未签名、已修改及系统消息标记，以及聊天验证警告 Toast；其他系统通知保持原行为。社交界面的聊天举报按钮隐藏且禁用，屏蔽及显示玩家按钮继续工作。

“仅显示安全聊天”在保护开启时固定为关闭，原版及 YZUI 中相应控件禁用或由既有布局隐藏。原始选项保留，关闭聊天保护后重新进入界面可恢复原行为。

Mojang 遥测独立默认禁用：关闭 Minecraft 遥测能力并在 Authlib 返回禁用的遥测会话。原版入口和 YZUI 分区默认隐藏；保留入口时，YZUI 遥测页显示已禁用提示。此设置不影响本模组服务器 Api、更新或音乐功能。

## 配置

服务端：`yzwc/server/config/global_settings.json`。

```json
{
  "chat_privacy_module": {
    "enabled": true,
    "require_client": true,
    "handshake_timeout_seconds": 10
  }
}
```

客户端：`yzwc/client/global_settings.json`。

```json
{
  "chat_privacy_module": {
    "enabled": true,
    "require_server": true,
    "hide_indicators": true,
    "hide_warning_toast": true
  },
  "telemetry_module": {
    "disabled": true,
    "hide_button": true
  }
}
```

模块总开关不是签名模式：客户端保护开启时始终剔除签名。举报按钮隐藏和安全聊天过滤关闭随聊天保护统一生效。

服务端 `/yzwc reload` 重读配置并对在线玩家重新握手；保护总开关改变时，断开在线玩家以便重连后重建聊天解码会话。只修改对端要求或超时，不会无条件断开已满足要求的连接。客户端修改配置后重启客户端。

服务端允许旧版或原版客户端时，将 `require_client` 设为 `false`；客户端允许未提供保护协议的服务器时，将 `require_server` 设为 `false`。开启保护的客户端仍不发送签名。服务端关闭保护时，默认要求服务端保护的客户端仍拒绝连接。

## 验证

```bash
python3 -B tools/verify_chat_privacy.py
python3 -B tools/verify_chat_messages.py
python3 -B tools/verify_chat_runtime.py
python3 -B tools/verify_java_types.py
```

可使用 `--java-home <JDK25目录>`；保护和类型检查可使用 `--classpath-file <每行一个真实依赖路径的文件>`。脚本在临时目录隔离检查，不执行 Gradle 构建或启动游戏。

保护回归包含真实数据包编解码、17 个 Mixin 变换、去签名后元数据与过滤结果复制、两端握手的拒绝/超时/连接隔离，以及原有聊天 HUD、频道和持久化归档回归。握手测试替换游戏与 Fabric 事件边界，执行真实处理器；元数据测试只替换无关的 Placeholder 初始化常量。

联机验收应覆盖两端默认配置成功连接、保护关闭或无协议时拒绝、聊天及各频道保留原样、私信和物品展示正常、后台同一消息无重复或丢失归档，以及原版/YZUI 的聊天举报和遥测入口符合配置。
