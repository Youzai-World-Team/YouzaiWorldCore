package top.csituka.youzaiworldcore.chat;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import top.csituka.youzaiworldcore.api.ApiHttp;
import top.csituka.youzaiworldcore.config.ChatArchiveSettings;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/** 持久化待发送队列。SQLite 写入与 HTTP 分别调度，API 离线不会阻塞游戏线程。 */
public final class ChatArchiveQueue implements AutoCloseable {
    private static final Gson JSON = new Gson();
    private static final int BATCH_LIMIT = 20;
    private static final int BYTE_LIMIT = 2 * 1024 * 1024;
    private final Connection database;
    private final ScheduledExecutorService workers;
    private final ScheduledFuture<?> upload;
    private long lastWarning;

    public ChatArchiveQueue(Path file) throws Exception {
        Files.createDirectories(file.getParent());
        Class.forName("org.sqlite.JDBC");
        database = DriverManager.getConnection("jdbc:sqlite:" + file.toAbsolutePath());
        try (var statement = database.createStatement()) {
            statement.execute("PRAGMA journal_mode=WAL");
            statement.execute("PRAGMA busy_timeout=5000");
            statement.execute(
                    "CREATE TABLE IF NOT EXISTS outbox (id TEXT PRIMARY KEY, payload TEXT NOT NULL, time INTEGER NOT NULL)");
        } catch (Exception error) {
            database.close();
            throw error;
        }
        workers = Executors.newScheduledThreadPool(2, runnable -> {
            Thread thread = new Thread(runnable, "YZWC-ChatArchive");
            thread.setDaemon(true);
            return thread;
        });
        upload = workers.scheduleWithFixedDelay(this::flush, 1, 5, TimeUnit.SECONDS);
    }

    public synchronized void enqueue(List<JsonObject> records) {
        if (records.isEmpty() || workers.isShutdown())
            return;
        @SuppressWarnings("null")
        var snapshot = records.stream().map(JsonObject::deepCopy).toList();
        workers.execute(() -> {
            synchronized (database) {
                try (var statement = database
                        .prepareStatement("INSERT OR IGNORE INTO outbox (id,payload,time) VALUES (?,?,?)")) {
                    database.setAutoCommit(false);
                    for (JsonObject record : snapshot) {
                        statement.setString(1, record.get("id").getAsString());
                        statement.setString(2, JSON.toJson(record));
                        statement.setLong(3, record.get("occurredAt").getAsLong());
                        statement.addBatch();
                    }
                    statement.executeBatch();
                    database.commit();
                } catch (Exception error) {
                    try {
                        database.rollback();
                    } catch (Exception ignored) {
                    }
                    DebugLogger.SERVER.exception("ChatArchive", "保存待发送聊天记录", error);
                } finally {
                    try {
                        database.setAutoCommit(true);
                    } catch (Exception ignored) {
                    }
                }
            }
        });
    }

    private void flush() {
        if (!ChatArchiveSettings.enabled())
            return;
        try {
            var ids = new ArrayList<String>();
            var records = new JsonArray();
            synchronized (database) {
                if (database.isClosed()) return;
                try (var statement = database
                        .prepareStatement("SELECT id,payload FROM outbox ORDER BY time,id LIMIT ?")) {
                    statement.setInt(1, BATCH_LIMIT);
                    try (var result = statement.executeQuery()) {
                        int bytes = 32;
                        while (result.next()) {
                            String payload = result.getString(2);
                            int size = payload.getBytes(StandardCharsets.UTF_8).length + 1;
                            if (!ids.isEmpty() && bytes + size > BYTE_LIMIT)
                                break;
                            ids.add(result.getString(1));
                            records.add(ApiHttp.parse(payload));
                            bytes += size;
                        }
                    }
                }
            }
            if (ids.isEmpty())
                return;
            var body = new JsonObject();
            body.add("records", records);
            var response = ApiHttp.request("POST", "/api/game/chat/archive", JSON.toJson(body));
            if (!ApiHttp.successful(response)
                    || ApiHttp.intValue(ApiHttp.parse(response.body()), "accepted", -1) != ids.size()) {
                if (System.currentTimeMillis() - lastWarning > 30_000) {
                    lastWarning = System.currentTimeMillis();
                    DebugLogger.SERVER.warn("ChatArchive", "聊天归档暂未送达，已保留待重试：{}",
                            response == null ? ApiHttp.failureMessage()
                                    : ApiHttp.responseMessage(ApiHttp.parse(response.body())));
                }
                return;
            }
            synchronized (database) {
                if (database.isClosed()) return;
                try (var statement = database.prepareStatement("DELETE FROM outbox WHERE id=?")) {
                    for (String id : ids) {
                        statement.setString(1, id);
                        statement.addBatch();
                    }
                    statement.executeBatch();
                }
            }
            DebugLogger.SERVER.debug("ChatArchive", "已归档 {} 条聊天记录", ids.size());
        } catch (Exception error) {
            DebugLogger.SERVER.exception("ChatArchive", "发送聊天归档", error);
        }
    }

    @Override
    public synchronized void close() {
        // 与 enqueue 的检查及提交互斥，停服时不会将拒绝执行异常抛回游戏线程。
        upload.cancel(true);
        workers.shutdown();
        boolean interrupted = false;
        try {
            var initial = awaitWorkers(5);
            interrupted = initial.interrupted();
            if (!initial.terminated()) {
                workers.shutdownNow();
                interrupted |= awaitWorkers(2).interrupted();
            }
        } finally {
            try {
                synchronized (database) {
                    database.close();
                }
            } catch (Exception error) {
                DebugLogger.SERVER.exception("ChatArchive", "关闭归档队列", error);
            }
            if (interrupted) Thread.currentThread().interrupt();
        }
    }

    private record AwaitResult(boolean terminated, boolean interrupted) { }

    /** 中断不跳过已接受记录的落盘等待，退出时仍保留调用者的中断状态。 */
    private AwaitResult awaitWorkers(int seconds) {
        boolean interrupted = false;
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(seconds);
        for (;;) {
            try {
                return new AwaitResult(workers.awaitTermination(Math.max(0, deadline - System.nanoTime()), TimeUnit.NANOSECONDS), interrupted);
            } catch (InterruptedException error) { interrupted = true; }
        }
    }
}
