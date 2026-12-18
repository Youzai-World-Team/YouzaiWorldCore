import com.sun.source.util.JavacTask;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaFileObject;
import javax.tools.ToolProvider;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.ArrayList;
import java.util.Arrays;

/** 使用已解析依赖执行 Java 类型和符号分析，不生成类文件或运行注解处理器。 */
public final class JavaSourceAnalysis {
    public static void main(String[] args) throws Exception {
        Path project = Path.of(args[0]);
        var flags = Arrays.asList(args);
        boolean showWarnings = flags.contains("--warnings");
        String classpath = String.join(java.io.File.pathSeparator, Files.readAllLines(Path.of(args[1])));
        var compiler = ToolProvider.getSystemJavaCompiler();
        var diagnostics = new DiagnosticCollector<JavaFileObject>();
        try (var manager = compiler.getStandardFileManager(diagnostics, null, StandardCharsets.UTF_8);
             var paths = Files.walk(project.resolve("src"))) {
            var sources = paths.filter(p -> p.toString().endsWith(".java")).toList();
            var options = new ArrayList<>(List.of("--release", "25", "-proc:none", "-Xmaxerrs", "1000",
                    "-Xmaxwarns", "10000", "-classpath", classpath));
            if (showWarnings) options.add("-Xlint:all");
            var task = (JavacTask) compiler.getTask(null, manager, diagnostics, options, null,
                    manager.getJavaFileObjectsFromPaths(sources));
            for (var _ : task.parse()) { }
            for (var _ : task.analyze()) { }
            long errors = 0;
            long warnings = 0;
            long sourceWarnings = 0;
            var report = new ArrayList<String>();
            report.add("kind\tcode\tfile\tline\tmessage");
            for (var diagnostic : diagnostics.getDiagnostics()) {
                boolean error = diagnostic.getKind() == Diagnostic.Kind.ERROR;
                boolean warning = diagnostic.getKind() == Diagnostic.Kind.WARNING
                        || diagnostic.getKind() == Diagnostic.Kind.MANDATORY_WARNING;
                if (error) errors++;
                if (warning) warnings++;
                var source = diagnostic.getSource();
                String file = source == null ? "<classpath>" : source.getName();
                if (warning && file.startsWith(project.resolve("src").toString() + java.io.File.separator)) sourceWarnings++;
                if (!error && !(showWarnings && warning)) continue;
                String message = diagnostic.getMessage(java.util.Locale.ROOT).replace('\n', ' ').replace('\t', ' ');
                System.out.println(file + ":" + diagnostic.getLineNumber() + ": " + diagnostic.getKind() + ": " + message);
                report.add(diagnostic.getKind() + "\t" + diagnostic.getCode() + "\t" + file
                        + "\t" + diagnostic.getLineNumber() + "\t" + message);
            }
            int reportFlag = flags.indexOf("--report");
            if (reportFlag >= 0) Files.write(Path.of(args[reportFlag + 1]), report, StandardCharsets.UTF_8);
            System.out.println("Java 类型与符号分析：" + sources.size() + " 个文件，" + errors + " 个错误，"
                    + sourceWarnings + " 个源码警告，" + (warnings - sourceWarnings) + " 个依赖警告。");
            long checkedWarnings = flags.contains("--project-only") ? sourceWarnings : warnings;
            if (errors > 0 || flags.contains("--fail-on-warnings") && checkedWarnings > 0) System.exit(1);
        }
    }
}
