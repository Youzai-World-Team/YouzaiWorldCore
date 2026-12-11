package top.csituka.youzaiworldcore.client.guidebook;

import com.google.gson.*;
import com.mojang.serialization.JsonOps;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.item.ItemStack;
import top.csituka.youzaiworldcore.guidebook.*;
import top.csituka.youzaiworldcore.network.GuideBookPackets;
import top.csituka.youzaiworldcore.util.DebugLogger;

import java.util.*;

/** 只读服务端快照、手册打开及自身领取/追踪请求，不在客户端决定完成或发放奖励。 */
@SuppressWarnings("null")
public final class GuideBookClient {
    private static final Gson GSON = new Gson();
    private static final GuideSnapshotAssembler ASSEMBLER = new GuideSnapshotAssembler();
    private static GuideDefinitions.Snapshot definitions = new GuideDefinitions.Snapshot(Map.of(), Map.of());
    private static GuidePlayerProgress progress = GuidePlayerProgress.EMPTY;
    private static JsonArray advancements = new JsonArray();
    private static String tracked = "", lastCompleted = "";
    private static long completedAt;
    private static boolean ready;
    private GuideBookClient() {}
    public static GuideDefinitions.Snapshot definitions() { return definitions; }
    public static GuidePlayerProgress progress() { return progress; }
    public static JsonArray advancements() { return advancements; }
    public static String tracked() { return tracked; }
    public static boolean ready() { return ready; }
    public static long completionAge() { return (System.nanoTime() - completedAt) / 1_000_000L; }
    public static void open() {
        if (!ClientPlayNetworking.canSend(GuideBookPackets.Action.ID)) return;
        Minecraft.getInstance().gui.setScreen(new GuideBookScreen()); request("sync", "");
    }
    public static void request(String action, String node) {
        if (ClientPlayNetworking.canSend(GuideBookPackets.Action.ID)) ClientPlayNetworking.send(new GuideBookPackets.Action(action, node));
    }
    public static void receive(GuideBookPackets.Snapshot packet) {
        try {
            var result = ASSEMBLER.accept(packet.revision(), packet.index(), packet.count(), packet.json());
            if (result.isEmpty()) return;
            JsonObject json = JsonParser.parseString(result.get()).getAsJsonObject();
            Map<String, JsonObject> routes = new LinkedHashMap<>(); Map<String, GuideDefinitions.Node> nodes = new LinkedHashMap<>();
            json.getAsJsonObject("routes").entrySet().forEach(entry -> routes.put(entry.getKey(), entry.getValue().getAsJsonObject()));
            json.getAsJsonObject("nodes").entrySet().forEach(entry -> nodes.put(entry.getKey(), GuideDefinitions.parseNode(entry.getKey(), entry.getValue().getAsJsonObject())));
            var next = new GuideDefinitions.Snapshot(routes, nodes);
            var nextProgress = Objects.requireNonNull(GSON.fromJson(json.get("progress"), GuidePlayerProgress.class));
            definitions = next; progress = nextProgress; tracked = json.get("tracked").getAsString();
            advancements = json.getAsJsonArray("advancements"); ready = true;
            JsonArray completed = json.getAsJsonArray("completed");
            if (!completed.isEmpty()) {
                lastCompleted = completed.get(completed.size() - 1).getAsString(); completedAt = System.nanoTime();
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 0.65f));
            }
            if (Minecraft.getInstance().gui.screen() instanceof GuideBookScreen screen) screen.stateUpdated();
        } catch (RuntimeException error) { DebugLogger.CLIENT.exception("GuideBook", "组装手册快照", error); }
    }
    public static GuideDefinitions.Node current() {
        if (completionAge() < 2500 && definitions.nodes.containsKey(lastCompleted)) return definitions.nodes.get(lastCompleted);
        if (definitions.nodes.containsKey(tracked)) return definitions.nodes.get(tracked);
        var pending = definitions.nodes.values().stream().filter(node -> pending(node.id())).findFirst();
        if (pending.isPresent()) return pending.get();
        return definitions.nodes.values().stream().filter(node -> !progress.node(node.id()).completed()
                && definitions.graph.isUnlocked(node.id(), parent -> progress.node(parent).completed()))
                .sorted(Comparator.comparing((GuideDefinitions.Node node) -> !node.main()).thenComparingInt(GuideDefinitions.Node::order))
                .findFirst().orElse(null);
    }
    public static boolean pending(String id) {
        var node = definitions.nodes.get(id); if (node == null) return false;
        var state = progress.node(id);
        return state.rewards().canClaimManual(state.completed(), !node.rewards().isEmpty());
    }
    public static boolean anyPending() { return definitions.nodes.keySet().stream().anyMatch(GuideBookClient::pending); }
    public static ItemStack icon(GuideDefinitions.Node node) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.level == null) return ItemStack.EMPTY;
        return ItemStack.CODEC.parse(minecraft.level.registryAccess().createSerializationContext(JsonOps.INSTANCE), node.icon()).getOrThrow();
    }
    public static void clear() {
        ASSEMBLER.clear(); definitions = new GuideDefinitions.Snapshot(Map.of(), Map.of()); progress = GuidePlayerProgress.EMPTY;
        advancements = new JsonArray(); tracked = ""; lastCompleted = ""; completedAt = 0; ready = false; GuideBookImages.clear();
    }
}
