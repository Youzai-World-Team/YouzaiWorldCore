package top.csituka.youzaiworldcore.client.feedback;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.SharedConstants;
import oshi.SystemInfo;
import top.csituka.youzaiworldcore.update.UpdateChecker;

/** 仅收集排错所需的版本和硬件型号，禁止枚举系统属性、环境变量、设备序列号或启动参数。 */
final class FeedbackEnvironment {
    private FeedbackEnvironment() {}

    static Map<String, String> collect() {
        Map<String, String> values = new LinkedHashMap<>();
        values.put("os", value(() -> System.getProperty("os.name") + " " + System.getProperty("os.version")
                + " " + System.getProperty("os.arch")));
        values.put("java", value(() -> System.getProperty("java.version") + " " + System.getProperty("java.vendor")));
        values.put("launcher", value(() -> System.getProperty("minecraft.launcher.brand", "未知")
                + " " + System.getProperty("minecraft.launcher.version", "")));
        values.put("memory", Runtime.getRuntime().maxMemory() / (1024 * 1024) + " MiB");
        values.put("minecraft", value(() -> SharedConstants.getCurrentVersion().name()));
        values.put("core", value(UpdateChecker::getCurrentVersionString));
        values.put("cpu", value(() -> new SystemInfo().getHardware().getProcessor().getProcessorIdentifier().getName()));
        values.put("gpu", value(() -> String.join(" / ", new SystemInfo().getHardware().getGraphicsCards().stream()
                .map(card -> card.getName()).toList())));
        return values;
    }

    private static String value(Supplier<String> read) {
        try {
            String result = read.get().strip();
            if (!result.isBlank()) return result.substring(0, Math.min(256, result.length()));
        } catch (RuntimeException | LinkageError ignored) {
            // 无法使用本机系统查询接口时，保留其他诊断项。
        }
        return "未知";
    }
}
