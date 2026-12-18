import com.google.gson.JsonObject;
import java.nio.file.Path;
import java.sql.DriverManager;
import java.util.ArrayList;
import top.csituka.youzaiworldcore.chat.ChatArchiveQueue;
import top.csituka.youzaiworldcore.api.ApiHttp;

/** 使用真实 SQLite 和队列实现，HTTP 边界替身控制确认结果。 */
public final class ChatArchiveQueueChecks {
    private static int checks;
    /** ack 是验证脚本提供的 HTTP 边界字段，不属于生产 ApiHttp。 */
    private static void acknowledge(int count) throws ReflectiveOperationException {
        ApiHttp.class.getField("ack").setInt(null, count);
    }
    private static void check(boolean value, String label) { checks++; if (!value) throw new AssertionError(label); }
    private static int count(Path path) throws Exception {
        try (var db = DriverManager.getConnection("jdbc:sqlite:" + path); var statement = db.createStatement();
                var result = statement.executeQuery("SELECT COUNT(*) FROM outbox")) { result.next(); return result.getInt(1); }
    }
    private static void shutdownRace(Path path, JsonObject record) throws Exception {
        var queue = new ChatArchiveQueue(path);
        var field = ChatArchiveQueue.class.getDeclaredField("workers"); field.setAccessible(true);
        var workers = (java.util.concurrent.ScheduledExecutorService) field.get(queue);
        var checked = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        var proxy = java.lang.reflect.Proxy.newProxyInstance(ChatArchiveQueueChecks.class.getClassLoader(),
                new Class<?>[] {java.util.concurrent.ScheduledExecutorService.class}, (object, method, args) -> {
                    if (method.getName().equals("isShutdown")) {
                        boolean shutdown = workers.isShutdown(); checked.countDown();
                        if (!release.await(3, java.util.concurrent.TimeUnit.SECONDS)) throw new AssertionError("竞态检查超时");
                        return shutdown;
                    }
                    try { return method.invoke(workers, args); }
                    catch (java.lang.reflect.InvocationTargetException error) { throw error.getCause(); }
                });
        field.set(queue, proxy);
        var failure = new java.util.concurrent.atomic.AtomicReference<Throwable>();
        Thread producer = new Thread(() -> { try { queue.enqueue(java.util.List.of(record)); } catch (Throwable error) { failure.set(error); } });
        Thread closer = new Thread(queue::close);
        try {
            producer.start(); check(checked.await(3, java.util.concurrent.TimeUnit.SECONDS), "提交任务已完成关闭状态检查");
            closer.start();
            long deadline = System.nanoTime() + java.util.concurrent.TimeUnit.SECONDS.toNanos(3);
            while (closer.isAlive() && closer.getState() != Thread.State.BLOCKED && System.nanoTime() < deadline) Thread.onSpinWait();
        } finally { release.countDown(); producer.join(5000); closer.join(5000); queue.close(); }
        check(!producer.isAlive() && !closer.isAlive() && failure.get() == null, "关闭与提交并发不会向调用方抛拒绝执行异常");
        check(count(path) == 1, "关闭前接受的记录完成持久化");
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
            acknowledge(-1); flush.invoke(queue); check(count(path) == 25, "API 失败保留重试记录");
            acknowledge(0); flush.invoke(queue); check(count(path) == 25, "确认数量不符不删除记录");
            acknowledge(20); flush.invoke(queue); check(count(path) == 5, "完整确认后仅删除已发送批次");
            acknowledge(5); flush.invoke(queue); check(count(path) == 0, "重启后可继续补传全部剩余记录");
        }
        shutdownRace(path.resolveSibling("race.db"), records.getFirst());
        var interrupted = new ChatArchiveQueue(path.resolveSibling("interrupted.db"));
        interrupted.enqueue(java.util.List.of(records.getFirst()));
        Thread.currentThread().interrupt(); interrupted.close();
        check(Thread.interrupted(), "关闭队列保留调用线程的中断状态");
        var field = ChatArchiveQueue.class.getDeclaredField("database"); field.setAccessible(true);
        check(((java.sql.Connection) field.get(interrupted)).isClosed(), "关闭等待被中断后仍释放数据库连接");
        check(count(path.resolveSibling("interrupted.db")) == 1, "调用线程中断不丢弃已接受的待写记录");
        System.out.println("聊天归档持久化和重试验证通过：" + checks + " 项断言。");
    }
}
