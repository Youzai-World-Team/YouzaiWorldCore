# 客户端启动时的必需模组检查

现有 Fabric 硬依赖声明保持不变。Loader 在 PreLaunch 前发现缺少 Core 前置或其他模组硬依赖时会先拒绝启动，本功能只能修复已通过 Loader 依赖解析、能进入 PreLaunch 的实例。

客户端在 Fabric `PreLaunch` 执行检查，复用原有 Swing 启动窗口与 `StartupLoadingStatus`。专用服务端和数据生成进程跳过。检查、下载及替换在独立工作线程执行，AWT 事件线程继续刷新阶段、当前模组和波浪进度条。下载时另行显示文件大小与实时速度。

## 使用

先在 YouzaiWorldApi 的「更新服务 → 必需模组检查」上传 `modrinth.index.json`，确认剔除项并发布，再分发客户端 Core。尚未发布清单、离线、API 故障和非法响应均会阻止客户端继续启动；管理员可以发布空清单，明确表示当前没有必需模组。

启动检查首先读取客户端 `yzwc/client/global_settings.json` 的既有更新开关：

```json
{
  "update_module": {
    "enabled": true,
    "check_on_startup": true,
    "show_on_title_screen": true
  }
}
```

`enabled` 或 `check_on_startup` 为 false 时，直接跳过必需模组检查，不读取服务端配置或发起更新请求。开发环境对应文件为 `run/yzwc/client/global_settings.json`，与普通客户端更新检查使用同一组开关。文件或键缺失时默认开启，首次 PreLaunch 不写出不完整配置，仍由正常客户端初始化生成完整默认文件。

客户端允许检查时，继续读取 `yzwc/server/config/global_settings.json` 的既有开关与 API 地址，不增加配置项：

```json
{
  "update_module": {
    "enabled": true,
    "check_on_startup_client": true,
    "show_on_title_screen": true,
    "announce_to_console": true
  },
  "api_module": {
    "base_url": "https://api.mcyzw.top",
    "timeout_seconds": 10
  }
}
```

服务端分节的 `enabled` 或 `check_on_startup_client` 为 false 时也完全跳过。两端任一启动开关关闭，都不会执行旧结果补偿、外部更新器、更新完成弹窗或基于缓存的拦截。`show_on_title_screen` 继续用于既有面板。本功能在标题页之前结束，不增加连接服务器时的阻断。客户端公开请求不使用 `server_key`，也不受账户网桥的 HMAC 开关影响。配置在 PreLaunch 通过既有强类型配置读取器单独读取，避免提前初始化 Minecraft 注册表；原有 `/yzwc reload` 仍重载服务端分节，下次启动从磁盘读取两端最新设置。

文件下载支持标准 301/302/303/307/308 重定向，每次跳转前校验 HTTPS 与 CDN 白名单，最多跟随五次；重定向响应体不会写入暂存 jar。

`api_module.timeout_seconds` 继续限制短 API 请求和建立连接。JAR 下载不限制总时长，只在连续 120 秒没有收到新字节时判定停滞；低速下载只要持续推进便可继续。窗口在当前模组下方显示最近两秒的下载速度与当前文件的已下载/总大小。单项下载失败最多尝试 3 次，轮换清单提供的白名单备用地址；每次使用独立暂存文件。失败日志显示模组、地址、尝试次数，停滞还显示无数据时长与已下载字节；成功后仍校验整包哈希和 Fabric 元数据。

## 判定和行为

- 从本实例 `mods/*.jar` 的 `fabric.mod.json` 读取 id、version；不根据文件名判断模组或版本。Core id `youzaiworldcore` 固定排除，不处理清单外的额外模组。
- 使用 Fabric Loader `Version.parse` 的精确分段比较。同版本必须匹配清单整包 SHA-512/SHA-1；更高版本必须通过 API 向 Modrinth 确认 SHA-512、平台项目和下载 jar 的真实 Fabric id/版本。平台校验不可用显示失败，校验不通过则修复为清单版本。
- 全部通过直接继续原启动流程。缺失、旧版本、重复 id 或哈希异常进入下载和替换；所有新 jar 都先校验整包哈希及 Fabric 元数据，再修改 mods。
- 旧文件重命名为 `<文件名.jar>.old`，新文件使用白名单下载链接中的文件名。所有目标校验成功后统一删除本批次的 `.old`。中途失败保留备份，不自动回滚。
- 完成后显示「模组更新已准备完毕，点击按钮关闭游戏，关闭后请再次启动游戏」，只有一个「关闭游戏」按钮。PreLaunch 线程持续等待，点击按钮终止 JVM，不进入 Minecraft 主窗口。
- 失败时同样不继续启动，窗口提供完整可滚动原因、日志与更新数据路径，以及关闭按钮。Minecraft 版本不符合 index 时仍检查，并在当前动作中提示版本差异。

## 文件占用与补偿

始终先尝试原地替换；只有明确的文件共享/占用异常才降级。普通权限不足、磁盘错误、校验失败不能误判为占用。不依据操作系统选择更新路径。

暂存区为 `yzwc/server/data/update_module/required-mods/session-<UUID>/`，不使用启动时被清空的 temp。其中保存校验过的 jar、`plan.properties`、外部进程的 `ready.properties`、`result.properties` 与诊断日志。`active.properties` 指向最近更新会话，`update.lock` 防止同一实例并发写入。

降级时复制仅依赖 JDK 的 `DeferredModUpdater` 类到会话目录，使用当前 Java 的独立进程启动。进程核验清单后握手，等待原 JVM 的 PID 与启动时间标识消失，再取得实例锁，重复执行同一落地规则并写原子结果标记。PID 启动时间避免 PID 重用误判。启动/握手失败直接进入可读失败态。

下次启动先等待仍运行的更新器、读取结果并校验落地文件，然后重新消费最新清单。缺失或失败标记不会成为永久缓存阻断；旧清单中的文件名参与下一批次补偿，以清理上次保留的备份。部分 `.incoming` 文件可重新复制，已正确安装的目标不会再被重命名。现存 `.old` 与仍存在的同名旧 jar 发生冲突时保留现场，并提示人工恢复。

## 验证

不执行整包 Gradle 构建；按项目约定使用隔离验证：

```bash
python3 -B tools/verify_required_mods.py
python3 -B tools/verify_java_types.py
```

第一项用临时实例执行真实文件操作、独立 JVM 等待与落地、同版本/更高版本/缺失/篡改判定、API 异常、HTTP 整体超时及响应上限、配置开关和阻塞期间的 AWT 定时器采样。第二项使用 IDE 已解析依赖检查所有 Java 源码符号与类型；均支持显式指定 JDK/依赖文件。

发行前仍需在真实 Fabric 客户端验收：无更新正常启动；完成/失败期间 Minecraft 主窗口不出现；关闭按钮退出；Windows 已打开 jar 的共享错误进入降级；退出后落地及重启检查通过。隔离测试验证了 AWT 定时器与阻塞线程共存，未替代实际桌面窗口和 Windows 文件共享模式的验收。
