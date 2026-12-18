# Java 警告检查

使用 JDK 25 和 IDE 已解析的真实依赖进行源码分析，不执行整包 Gradle 构建，不修改第三方 JAR。

## 检查入口

```bash
python3 -B tools/verify_java_types.py --java-home <JDK25目录> --warnings --project-only --fail-on-warnings
python3 -B tools/verify_java_warnings.py --java-home <JDK25目录>
python3 -B tools/verify_invisibility.py --java-home <JDK25目录>
python3 -B tools/verify_required_mods.py --java-home <JDK25目录>
```

`verify_java_types.py` 使用 javac 完整 lint，分别报告源码与依赖警告。`--project-only` 仅改变警告失败门槛，依赖警告仍会打印并写入 `--report <TSV路径>`，不关闭任何 lint 类别。

`verify_java_warnings.py` 使用 VS Code Java 扩展中的 Eclipse 编译器，也可用 `--ecj-jar` 指定。`java-warning-settings.properties` 沿用项目的 JSpecify 空值设置，并显式启用未使用导入、局部变量、私有成员、原始泛型、未检查转换、弃用、死代码和序列化警告。每次先验证故意包含空值解引用和未使用成员的探针，避免配置变化导致“没有执行检查却报告零警告”。可用 `--report <JSON路径>` 保存诊断。

所有工具均可通过 `--classpath-file` 指定每行一个依赖路径的文件。IDE 尚未刷新时，分析工具会补齐项目已声明且已经缓存的 Error Prone 注解依赖。

全部 Java 验证入口位于标准目录 `src/verification/java`，包名与子目录一致，属于独立的 Gradle `verification` 源集。该源集同时使用 `main` 和 `client` 的类路径参与 IDE 类型检查，不进入发行 JAR；Python 脚本仍在临时目录按实际依赖和测试替身执行隔离验证。替身专用字段、构造器和事件触发器通过显式反射边界访问，避免将不存在于真实 Minecraft API 的成员混入源码类型检查。修改 Gradle 配置后，若 VS Code 仍显示“not on the classpath”，执行命令面板的 `Java: Reload Projects` 刷新项目模型。

## 已处理的警告

| javac 类别 | 初始数量 | 修复后 |
| --- | ---: | ---: |
| 项目源码 | 23 | 0 |
| Gson / Guava 缺失编译期注解 | 61 | 0 |
| Minecraft 自带 JOML 类文件元数据 | 8 | 8 |

没有继承用途的具体实现类设为 `final`，阻止构造过程中调用尚未初始化的派生实现。两个可序列化类补齐 `serialVersionUID`；注册表明确使用实际可序列化的 `HashBiMap` 类型。移除冗余强制转换和悬空文档注释，更新器在持有锁后验证锁仍有效。

无线红石公共基类需要继续继承，保留显式 `POWERED=false` 初始化。原版布尔属性的首值是 `true`，不能通过删除初始化消除警告。其构造器仅对 `this-escape` 做局部抑制：已核验原版 `registerDefaultState` 为 `final`，方法只写入自身字段，不向外部发布对象。序列化与布尔属性行为由 `EnchantmentWarningChecks` 验证。

Gson / Guava 的 Error Prone 注解通过 `compileOnly` 声明，不打包到模组。隐身回归改用项目已有 Reflect 库创建只读取 UUID 的测试对象，消除测试代码直接依赖 `sun.misc.Unsafe` 的编译警告。隔离 Mixin 服务仍需实现上游已弃用的 `IClassProvider.getClassPath`，仅在这个必须实现的方法上说明并抑制弃用警告。

## 依赖与验证边界

JOML 1.10.9 的部分类文件声明版本为 46，却携带版本 52 才引入的类型注解属性，javac 会报告 `future.attr`。这是上游类文件元数据问题；保留报告，不覆盖 Minecraft 的数学库或修改缓存 JAR。JDK 25 运行原版 JOML 时也可能报告其内部 Unsafe 内存访问弃用警告。

源码检查与实际 Mixin 变换不能替代多人联机游戏验收；隐身验收步骤见 [隐身说明](INVISIBILITY.md)。
