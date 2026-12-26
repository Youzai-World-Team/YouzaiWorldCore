package top.csituka.youzaiworldcore.client.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;
import net.minecraft.network.chat.Component;

/** 临时消息区域的独立状态；固定模式两分钟清空，弹幕按空闲轨道依次进入。 */
public final class ChatTransientMessages {
    public static final long IDLE_TIMEOUT = 120_000;
    public static final double SPEED = 36;
    public static final class Message {
        public final Component content;
        public int count = 1, lane = -1;
        public long start = -1;
        Message(Component content) { this.content = content; }
    }
    private final List<Message> fixed = new ArrayList<>(), barrage = new ArrayList<>();
    private long lastMessage;
    private long[] lanes = new long[0];
    private int areaWidth;

    public void add(Component content, long now) {
        lastMessage = now;
        Message repeated = fixed.stream().filter(message -> message.content.equals(content)).findFirst().orElse(null);
        if (repeated != null) { fixed.remove(repeated); repeated.count++; fixed.add(repeated); }
        else fixed.add(new Message(content));
        barrage.add(new Message(content));
        while (fixed.size() > 256) fixed.removeFirst();
        while (barrage.size() > 256) barrage.removeFirst();
    }
    public List<Message> fixed(long now) {
        if (now - lastMessage >= IDLE_TIMEOUT) fixed.clear();
        return List.copyOf(fixed);
    }
    public void removeFixed(Message message) { fixed.remove(message); }

    public List<Message> barrage(long now, int width, int laneCount, ToIntFunction<Component> measure) {
        laneCount = Math.max(1, laneCount);
        if (lanes.length != laneCount || areaWidth != width) {
            lanes = new long[laneCount]; areaWidth = width;
            for (Message message : barrage) { message.start = -1; message.lane = -1; }
        }
        barrage.removeIf(message -> message.start >= 0 && x(message, now, width) + measure.applyAsInt(message.content) < 0);
        for (Message message : barrage) if (message.start < 0) {
            int lane = 0;
            for (int i = 1; i < lanes.length; i++) if (lanes[i] < lanes[lane]) lane = i;
            message.lane = lane; message.start = Math.max(now, lanes[lane]);
            lanes[lane] = message.start + (long) ((measure.applyAsInt(message.content) + 24) / SPEED * 1000);
        }
        return List.copyOf(barrage);
    }
    public static double x(Message message, long now, int width) { return width - Math.max(0, now - message.start) / 1000.0 * SPEED; }
    public void clear() { fixed.clear(); barrage.clear(); lanes = new long[0]; lastMessage = 0; }
}
