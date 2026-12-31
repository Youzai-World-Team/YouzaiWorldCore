# 标题页与资源重载界面

选择「全新布局」时，标题页保留原版旋转全景，使用薄荷绿 MD3 配色、圆角卡片和统一按钮。左侧的加入服务器、选项、退出及开发者入口与设置页共用分组列表行，直接浮在全景上，无独立底板或小标题；右侧为公告或更新信息。正文独立滚动，下载与忽略按钮固定在卡片底部，支持滚轮以及 Page Up / Page Down / Home / End。紧凑窗口缩减留白和标志尺寸。

全景上的副标题和版本文字共用圆形外轮廓。字形首次进入描边图集时，按四倍采样的灰度覆盖率计算边缘，保留透明留白。绘制时先提交轮廓，再在同一基线绘制一次正文。表情、私用符号和缺字只在描边层保留占位。

标题页右上角提供「切换深色 / 切换浅色」。它与设置页共用 `ClientExternalSettings.setYzuiTheme`，即时生效并保存到 `yzwc/client/global_settings.json` 的 `core_module.yzui_theme`。资源重载界面、标题文字、按钮、卡片及滚动条都读取该主题。

资源重载使用跟随深浅主题的纯色背景。彩色品牌标志下方只显示 MD3 Expressive 波浪进度条。活动段平滑追随加载进度，保留与剩余轨道的间隔和右端终点标记；加载完成时波纹收平、轨道填满，再随原版界面淡出。简洁低特效或关闭界面动画时使用静态直线，直接显示实际进度。首次启动仅用提前注册的标志纹理与几何绘制，不依赖字体。仅替换绘制调用，原版进度采样、完成及异常回调、资源应用和 Overlay 关闭逻辑保持原样。选择「原版布局」或「原版 UI」后 `LoadingOverlayMixin` 的全部注入（背景、清除色、标志绘制、进度条取消）逐项放行，启动遮罩恢复原版纯色背景、原版标志与原版进度条。

标题页和加载页统一复用 `src/client/resources/assets/youzaiworldcore/textures/gui/startup/logo.png`，与官网静态资源的 `public/images/uzw-tm.png` 内容完全一致。保留原有彩色图案，只裁去透明留白并等比缩放。加载页的提前注册纹理直接从 classpath 读取该图，不再读取旧 `mojangstudios.png`；标题页也不再使用旧 `yzw-logo.png`。

## 启动前的模组加载弹窗

Minecraft 主窗口出现前，`StartupSplashWindow` 使用独立的 Swing 弹窗显示 Fabric 模组入口点进度。Linux 使用默认图形配置、不透明背景和 Swing 双缓冲；圆角由原生窗口形状裁剪实现，窗口系统不支持时使用矩形。此路径避免逐像素透明背景在清空和绘制子组件之间显示中间状态。其他系统继续按图形设备能力使用抗锯齿透明圆角。

按住鼠标左键拖动窗口留白、标志或底部状态区即可移动独立窗口。按钮、错误详情选取和滚动条保留各自的鼠标操作。最小化和关闭按钮的悬停底色采用 8 像素圆角，按钮组距顶部和右侧各 8 像素，关闭按钮右上角与窗口的 16 像素外圆角同心。更新结果窗口放大时使用实际窗口尺寸重新裁剪。

![独立启动窗口的悬停效果，左侧为最小化，右侧为关闭](images/yzui-startup-controls.png)

波浪条按阶段权重表示独立窗口内的加载进度。曲线采用亚像素坐标，相邻三次贝塞尔曲线共用切线，波峰连续移动，末端平滑收束。窗口单独显示阶段、当前任务和下载速度。

- 正常启动时，模组检查占前 10%，公共入口和客户端入口各占 45%。图形后端初始化前请求立即绘制满格帧，最多等待 250 毫秒，游戏窗口创建后关闭独立窗口。首次资源加载和后续 F3+T 都从零单独计量。
- 需要更新并重启时，检查占前 10%，下载占 80%，替换和准备重启占最后 10%。重试不会让进度倒退，失败时保留最后读数并切换红色提示。
- Fabric 正在执行一个入口时，模组内部步骤只占该入口的份额。无法追踪其他模组时以本模组的注册步骤计量。

## 启动窗口与游戏内的几何加载动画

![几何加载动画：左为启动窗口，右为游戏内](images/yzui-loading.gif)

两处共用 [LoadingIndicator](../src/client/java/top/csituka/youzaiworldcore/client/render/LoadingIndicator.java)，对应 picpony-front 首页图片卡片的默认加载占位：柔和星芒、九瓣饼干、五边形、胶囊、太阳、四瓣饼干和椭圆依次变形，无底盘。每 650 毫秒变形一次，同时匀速旋转 50° 并弹性旋转 90°。图中左侧来自 Swing 组件，右侧由游戏内组件提交的顶点离线绘制，使用纯色背景便于比较。

启动窗口按本机「使用 OPPO Sans 字体」选择正文，默认使用系统字体。启动窗口每 16 毫秒请求重绘，停止后保留当前帧。选择「全新布局」时，游戏内的世界加载（`LevelLoadingScreen`）、保存世界与准备资源（`ProgressScreen`、`GenericMessageScreen`）、连接服务器（`ConnectScreen`）共用同一时钟和左下角布局，右侧保留状态文字与可用的世界加载进度，背景由原版页面提供。

选择「原版布局」或「原版 UI」后，原版标题、世界加载、保存和连接界面恢复原有布局与状态文字，按钮外观依 UI 偏好而定。使用「全新布局」并关闭界面动画或选择简洁低特效时，游戏内停在静态星芒。卸载世界时临时停用的页面过渡不影响加载动画。

## 客户端测试路径

| 路径 | 预期结果 |
| --- | --- |
| 启动客户端 → 标题页 | 独立窗口在切换前填满，游戏内单独显示资源进度。标志无白块或拉伸，全景上的副标题和版本文字边缘平滑 |
| 标题页 → 切换深色 / 切换浅色 | 界面配色即时更新，标志保留原色；按钮名称表示下一次切换的主题 |
| 标题页 → 选项 → YouzaiWorldCore 外观设置 → 修改主题 → 返回 | 标题页与设置页主题一致；重启客户端后加载页继续使用保存的主题 |
| 游戏中 F3+T；选项 → 资源包 → 更换资源包 → 完成 | 单一纯色背景跟随当前主题，无层叠卡片与标志上方装饰点；波纹移动且不显示百分比，填满后淡出，回到原有页面或游戏 |
| 标题页 → 调整窗口 / GUI 缩放 | 从 320×240 GUI 尺寸到宽屏，标志、副标题、卡片与按钮不重叠、不出屏 |
| 长公告 / 长更新日志 → 在正文上滚轮 | 能滚到最后一行；滚动条位置正确；下载和忽略按钮不随正文移动 |
| 长公告 / 长更新日志 → Page Up / Page Down / Home / End | 能翻页、返回顶部与到达末尾；Tab 与 Enter / 空格继续控制按钮 |
| 可选更新 → 前往下载 / 忽略 | 下载先打开链接确认；忽略后恢复公告，已忽略版本重启后不再提示 |
| 强制更新 → 加入服务器 | 显示强制更新弹窗；标题页不显示忽略入口 |
| 开发版 Player数字账号 → 加入服务器 | 保留原有加入限制弹窗 |
| 开发者模式 → 测试入口 | dedicated 模式连接配置地址；其余模式进入单人世界选择 |
| 标题页 → 退出 → 取消；标题页 → 选项 → 返回 | 返回同一标题布局；弹窗及普通页面沿用现有背景规则 |
| 设置中禁用界面动画 → 返回 / 重载资源 | 标题操作正常显示；资源重载仍按原版生命周期完成，不残留遮罩 |
| 进入／退出世界、保存世界、连接服务器 | 左下角实心图案连续旋转变形，换页时不重置；与右侧文字不重叠 |
| 极简风格 或 关闭界面动画 → 进入世界 | 左下角显示静态星芒，状态文字正常更新 |

可在 Linux X11、Wayland／XWayland 和 Windows 启动客户端，检查切走再恢复窗口后是否有背景透出、文字闪烁或残影。使用 JVM 开关 `-Dyouzaiworldcore.test.startup_failure=true` 验证失败提示、红色背景和动画停止。

## 自动检查与验证边界

```powershell
python -B tools/verify_yzui_title_loading.py --java-home 'C:/Program Files/Java/25'
```

该检查执行实际 Java 布局、滚动状态、圆角绘制和加载渲染器，使用记录绘制调用的 Minecraft 替身。覆盖 126 组标题布局、320 组加载绘制状态，验证按钮几何、正文与固定操作区、滚动边界、标志 UV、弹簧推进、波纹与终点、关闭动画、进度边界、淡出透明度和两种主题的对比度。标志测试从真实 classpath 读取 PNG，核对尺寸、透明留白、等比缩放及原色保留。同时检查十种语言的新增文案、JSON 重复键和编码。

启动窗口绘制、变形轮廓与边界、嵌套入口和独立窗口满格交接、下载重试、图标库完整性与失败提示由 `tools/verify_required_mods.py` 检查。

未运行 build、游戏或开发服务器；绘制记录预览和上述自动检查不能替代实际客户端的输入、旁白、GPU、第三方 Mixin 组合及完整资源重载验收。

## 修改文件

- `src/client/java/top/csituka/youzaiworldcore/client/screen/title/TitleMenuLayout.java`：标题页统一几何布局。
- `src/client/java/top/csituka/youzaiworldcore/client/screen/title/YzuiTitleMenu.java`：主题控件、公告滚动和原有入口逻辑。
- `src/client/java/top/csituka/youzaiworldcore/client/render/YzuiLoadingRenderer.java`：无字体依赖的纯色加载界面。
- `LoadingProgress`：两个窗口共用的临界阻尼进度和行进波形。游戏内由 `YzuiWave` 提交连续网格，独立窗口由 `StartupProgressBar` 绘制。
- `src/client/java/top/csituka/youzaiworldcore/client/render/YzuiBrandLogo.java`：共用彩色标志及启动阶段资源读取。
- `src/client/java/top/csituka/youzaiworldcore/mixin/client/LogoTextureMixin.java`：将原版提前注册纹理的数据来源切换为官网标志。
- `src/client/java/top/csituka/youzaiworldcore/mixin/client/TitleScreenMixin.java`：标题页生命周期与绘制接入。
- `src/client/java/top/csituka/youzaiworldcore/mixin/client/LoadingOverlayMixin.java`：替换资源重载视觉。
- `src/client/java/top/csituka/youzaiworldcore/mixin/client/MouseHandlerScrollMixin.java`：标题正文滚动命中与 Overlay 输入保护。
- `src/main/java/top/csituka/youzaiworldcore/update/TitleScreenScrollState.java`：按实际视口计算并约束滚动范围。
- `src/main/resources/assets/youzaiworldcore/lang/{zh_cn,zh_tw,zh_hk,lzh,en_us,en_gb,de_de,es_es,fr_fr,ru_ru}.json`：标题副标题、操作区名称与主题按钮文案。
- `tools/verify_yzui_title_loading.py`：专项回归检查。
- `docs/YZUI_TITLE_LOADING.md`：实现说明、验证边界和手动测试路径。
