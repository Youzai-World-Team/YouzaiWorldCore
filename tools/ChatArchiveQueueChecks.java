import com.google.gson.JsonObject;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.ArrayList;
import top.csituka.youzaiworldcore.chat.ChatArchiveQueue;
import top.csituka.youzaiworldcore.api.ApiHttp;

/** 使用真实 SQLite 和队列实现，HTTP 边界替身控制确认结果。 */
public final class ChatArchiveQueueChecks {
    private static int checks;
    private static void check(boolean value, String label) { checks++; if (!value) throw new AssertionError(label); }
    private static int count(Path path) throws Exception {
        try (var db = DriverManager.getConnection("jdbc:sqlite:" + path); var statement = db.createStatement();
                var result = statement.executeQuery("SELECT COUNT(*) FROM outbox")) { result.next(); return result.getInt(1); }
    }
    public static void main(String[] args) throws Exception {
        Path path = Path.of(args[0]);
        var records = new ArrayList<JsonObject>();
        for (int i = 0; i < 25; i++) {
            var record = new JsonObject(); record.addProperty("id", "message-" + i);
            record.addProperty("occurredAt", i); record.addProperty("content", "待发送消息"); records.add(record);
        }
        try (var queue = new ChatArchiveQueue(path)) { queue.enqueue(records); queue.enqueue(records); }
        check(count(path) == 25, "停止后仍保存全部记录，重复 ID 不重复落队列");
        var flush = ChatArchiveQueue.class.getDeclaredMethod("flush"); flush.setAccessible(true);
        try (var queue = new ChatArchiveQueue(path)) {
            ApiHttp.ack = -1; flush.invoke(queue); check(count(path) == 25, "API 失败保留重试记录");
            ApiHttp.ack = 0; flush.invoke(queue); check(count(path) == 25, "确认数量不符不删除记录");
            ApiHttp.ack = 20; flush.invoke(queue); check(count(path) == 5, "完整确认后仅删除已发送批次");
            ApiHttp.ack = 5; flush.invoke(queue); check(count(path) == 0, "重启后可继续补传全部剩余记录");
        }
        System.out.println("聊天归档持久化和重试验证通过：" + checks + " 项断言。");
    }
}
