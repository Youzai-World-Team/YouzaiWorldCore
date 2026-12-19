# /yzwc 客户端命令分流

修复客户端发送 `/yzwc md list` 等服务端命令时，报告「错误的命令参数，位于第 5 个字符」的问题。Fabric 会先使用客户端命令树解析 `/yzwc`；缺少服务端子节点时，客户端会拦截命令，服务端尚未收到请求。旧占位镜像依赖人工同步，新增 `md` 等分支容易遗漏。

`ClientCommandSuggestionsMixin` 在真实 Fabric `ClientCommandInternals.executeCommand` 的入口调用 `YzwcClientCommandRouting`：

- 客户端解析得到实际执行器时，继续交给 Fabric 执行本机命令，包括本机设置，以及发送玩法数据包的客户端命令。
- 客户端没有执行器时，返回 `false`，由原版发送流程将原始命令交给服务端。`md`、旧占位分支及未来新增的服务端分支均适用，参数与权限由服务端命令树检查。
- 明确属于客户端命令的参数错误继续由 Fabric 提示；分流本身只解析，不执行动作或发送数据包。

音乐凭据命令继续先走原有处理流程；消息点击触发的本机命令继续使用 Fabric 的确认流程。已有聊天配色、动态光源和音乐补全恢复逻辑保持生效。`YzwcServerMirrorCommand` 保留旧补全占位节点，服务端新分支无需再向镜像维护一份执行名单。

## 验证

使用本机已解析的依赖与临时目录，不运行整包 Gradle 构建，不改写开发存档：

```bash
python3 -B tools/verify_command_routing.py
python3 -B tools/verify_commands.py --java-home <JDK25目录>
python3 -B tools/verify_chat_runtime.py
python3 -B tools/verify_chat_messages.py
python3 -B tools/verify_java_types.py --warnings --project-only --fail-on-warnings
python3 -B tools/verify_java_warnings.py
```

2026-12-19 验证结果：

- 真实 Fabric 执行器首先复现第 5 字符错误，再加载真实 Mixin 变换后的执行器；54 项断言通过，覆盖服务端分支转发、本机动作只执行一次、参数错误、相似根名称及消息点击来源。
- 旧命令及初始化回归 45 项断言、原版聊天和补全回归 3649 项断言、聊天消息回归 493 项断言通过。
- 1045 个 Java 文件的 javac 类型分析与 Eclipse 源码检查均为 0 错误、0 源码警告。javac 另报告 8 个现有依赖元数据警告；Eclipse 警告探针和 72 项行为断言通过。

未进行真人客户端联机或 GUI 手测。修复需要构建更新后的模组并重启客户端；服务端 `md` 指令仍要求管理员权限。
