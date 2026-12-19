"""冒险等级公式、经验累加、每 10 级属性点与 unsigned int 上限回归。"""
import argparse
import subprocess
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MAIN = ROOT / "src/main/java/top/csituka/youzaiworldcore"
P = "top.csituka.youzaiworldcore"
STUBS = {}

def stub(name, body):
    package, _, _ = name.rpartition(".")
    STUBS[name.replace(".", "/") + ".java"] = "package " + package + ";\n" + body

stub("net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents", """
public class PlayerBlockBreakEvents {
    public interface After { void after(Object level, Object player, Object pos, Object state, Object blockEntity); }
    public static class Event { public void register(After event) {} }
    public static final Event AFTER = new Event();
}
""")
stub("net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents", """
public class ServerLifecycleEvents {
    public interface Start { void on(Object server); }
    public static class Event { public void register(Start event) {} }
    public static final Event SERVER_STARTING = new Event();
    public static final Event SERVER_STOPPING = new Event();
}
""")
stub("net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents", """
public class ServerPlayConnectionEvents {
    public interface JoinHandler { void on(Handler handler, Object sender, Server server); }
    public static class Handler { public net.minecraft.server.level.ServerPlayer getPlayer() { return null; } }
    public static class Server { public void execute(Runnable task) {} }
    public static class Event { public void register(JoinHandler event) {} }
    public static final Event JOIN = new Event();
}
""")
stub("net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking", """
public class ServerPlayNetworking {
    public static int sent;
    public static void send(net.minecraft.server.level.ServerPlayer player, Object payload) { sent++; }
}
""")
stub("net.minecraft.network.chat.Component", """
public class Component {
    public String getString() { return "Player"; }
    public static Component literal(String value) { return new Component(); }
}
""")
stub("net.minecraft.server.level.ServerPlayer", """
import java.util.UUID;
public class ServerPlayer {
    private final UUID id;
    public ServerPlayer(UUID id) { this.id = id; }
    public UUID getUUID() { return id; }
    public boolean isCreative() { return false; }
    public net.minecraft.network.chat.Component getName() { return new net.minecraft.network.chat.Component(); }
}
""")
stub(P + ".network.LevelExpSyncPayload", """
public record LevelExpSyncPayload(long level, long currentExp, long neededExp, long gainedExp, boolean leveledUp) {}
""")
stub(P + ".util.DebugLogger", """
public final class DebugLogger {
    public static final int LEVEL_DEBUG = 3;
    public static final DebugLogger SERVER = new DebugLogger();
    public static boolean isEnabled(int level) { return false; }
    public void entering(String a, String b) {}
    public void exiting(String a, String b) {}
    public void info(String a, String b, Object... args) {}
    public void trace(String a, String b, Object... args) {}
}
""")
stub(P + ".skill.PlayerLevelStorage", """
import java.util.*;
import top.csituka.youzaiworldcore.skill.PlayerLevelData;
public class PlayerLevelStorage {
    public static final Map<UUID, PlayerLevelData> data = new HashMap<>();
    public static PlayerLevelData getOrCreate(UUID id, String name) {
        return data.computeIfAbsent(id, key -> new PlayerLevelData(key, name));
    }
    public static void initialize() {}
    public static void markDirty(UUID id) {}
    public static void forceSave() {}
}
""")
stub(P + ".skill.PlayerAttributeStorage", "public class PlayerAttributeStorage { public static void forceSave() {} }")
stub(P + ".skill.AttributeManager", """
import java.util.*;
import net.minecraft.server.level.ServerPlayer;
public class AttributeManager {
    public static final Map<UUID, Long> points = new HashMap<>();
    public static int synced, resets;
    public static void grantSkillPoints(UUID id, String name, long amount) {
        points.merge(id, amount, Long::sum);
    }
    public static void syncToClient(ServerPlayer player) { synced++; }
    public static void resetAttributes(ServerPlayer player) { points.remove(player.getUUID()); resets++; }
}
""")

CHECK = """
import java.util.UUID;
import top.csituka.youzaiworldcore.skill.*;
import net.minecraft.server.level.ServerPlayer;
public class LevelChecks {
    static int checks;
    static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }
    public static void main(String[] args) {
        long max = AdventureLevelManager.UNSIGNED_INT_MAX;
        check(max == 4294967295L, "unsigned int 上限错误");
        check(AdventureLevelManager.expForNextLevel(1) == 200, "一级升级经验错误");
        check(AdventureLevelManager.expForNextLevel(Long.MAX_VALUE) == max, "单级经验未钳制到上限");
        check(AdventureLevelManager.totalExpForLevel(max) == max, "总经验未钳制到上限");
        check(AdventureLevelManager.getLevelFromExp(0) == 1, "零经验应为一級");
        long exp10 = AdventureLevelManager.totalExpForLevel(10);
        check(AdventureLevelManager.getLevelFromExp(exp10) == 10, "总经验反算等级错误");
        check(AdventureLevelManager.getCurrentLevelExp(exp10) == 0, "等级起点经验应为零");

        PlayerLevelData data = new PlayerLevelData(new UUID(1, 2), "tester");
        data.setExp(max);
        check(data.totalExp == max, "设置经验未钳制");
        data.addExp(Long.MAX_VALUE);
        check(data.totalExp == max, "累加经验溢出");
        long naturalMaxLevel = data.getLevel();
        check(naturalMaxLevel > 1 && naturalMaxLevel < max, "自然等级范围异常");
        data.addLevel(Long.MAX_VALUE);
        check(data.level == max && data.totalExp == max, "等级上限或溢出钳制失败");
        data.setLevel(0);
        check(data.level == 1 && data.totalExp == 0, "等级下限错误");
        data.setLevel(15);
        check(data.level == 15 && data.totalExp == AdventureLevelManager.totalExpForLevel(15), "设置等级未同步经验");
        data.addLevel(5);
        check(data.level == 20, "增加等级错误");
        data.reset();
        check(data.level == 1 && data.totalExp == 0, "数据重置错误");

        ServerPlayer player = new ServerPlayer(new UUID(3, 4));
        AdventureLevelManager.addExp(player, exp10);
        check(AttributeManager.points.getOrDefault(player.getUUID(), 0L) == 1L, "达到 10 级未发放属性点");
        check(AttributeManager.synced > 0, "升级未同步属性");
        AdventureLevelManager.addLevel(player, 10);
        check(AttributeManager.points.get(player.getUUID()) == 2L, "每提升 10 级未再次发放属性点");
        AdventureLevelManager.addExp(player, 4294967296L);
        check(PlayerLevelStorage.getOrCreate(player.getUUID(), "Player").totalExp == max, "玩家经验未钳制到上限");
        AdventureLevelManager.addExp(player, 4294967296L);
        check(PlayerLevelStorage.getOrCreate(player.getUUID(), "Player").totalExp == max, "玩家经验超出后未保持上限");
        AdventureLevelManager.reset(player);
        PlayerLevelData reset = PlayerLevelStorage.getOrCreate(player.getUUID(), "Player");
        check(reset.level == 1 && reset.totalExp == 0 && AttributeManager.resets == 1, "重置未清理等级与属性");
        System.out.println("冒险等级模块回归通过：" + checks + " 项断言。");
    }
}
"""

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--java-home")
    args = parser.parse_args()
    binary = Path(args.java_home) / "bin" if args.java_home else Path("/usr/bin")
    gson = sorted((Path.home() / ".gradle/caches/modules-2/files-2.1/com.google.code.gson/gson").glob("2.14.0/*/gson-2.14.0.jar"))
    assert gson
    prod = [MAIN / "skill/AdventureLevelManager.java", MAIN / "skill/PlayerLevelData.java"]
    with tempfile.TemporaryDirectory(prefix=".tmp-level-", dir=ROOT) as directory:
        temp = Path(directory)
        sources = []
        for path, body in {**STUBS, "LevelChecks.java": CHECK}.items():
            file = temp / path
            file.parent.mkdir(parents=True, exist_ok=True)
            file.write_text(body, encoding="utf-8")
            sources.append(str(file))
        result = subprocess.run([str(binary / "javac"), "--release", "25", "-encoding", "UTF-8",
                                 "-cp", str(gson[0]), "-d", str(temp), *sources, *map(str, prod)],
                                cwd=ROOT, capture_output=True, text=True)
        if result.returncode:
            print(result.stderr)
            raise SystemExit(result.returncode)
        subprocess.run([str(binary / "java"), "-cp", str(temp) + ":" + str(gson[0]), "LevelChecks"],
                       cwd=ROOT, check=True)

if __name__ == "__main__":
    main()
