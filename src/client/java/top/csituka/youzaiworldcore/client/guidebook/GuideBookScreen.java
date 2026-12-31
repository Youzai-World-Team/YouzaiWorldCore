package top.csituka.youzaiworldcore.client.guidebook;

import top.csituka.youzaiworldcore.client.animation.YzuiScroll;
import top.csituka.youzaiworldcore.client.render.MdiIcon;
import com.google.gson.*;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import top.csituka.youzaiworldcore.client.screen.widget.YzuiSearchBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.ConfirmLinkScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;
import top.csituka.youzaiworldcore.client.render.RoundedRect;
import top.csituka.youzaiworldcore.client.render.YzuiRipple;
import top.csituka.youzaiworldcore.client.render.YzuiTheme;
import top.csituka.youzaiworldcore.client.screen.YzuiMenuScreen;
import top.csituka.youzaiworldcore.client.screen.widget.TransparentButton;
import top.csituka.youzaiworldcore.guidebook.GuideDefinitions;
import java.net.URI;
import java.util.*;

/** YZUI 指引树：路线切换、拖动缩放、搜索、详情、手动追踪和领奖，另列未插入的原版进度。 */
@SuppressWarnings("null")
public final class GuideBookScreen extends Screen implements YzuiMenuScreen {
    private static final String ADVANCEMENTS = "__advancements";

    private record Point(int x, int y) {
    }

    private record Hit(int x, int y, int width, int height, JsonObject reference) {
    }

    private final Map<String, Point> positions = new LinkedHashMap<>();
    private final List<Hit> references = new ArrayList<>();
    private final Object nodePress = new Object(), routePress = new Object();
    private String pressedNode = "";
    private String route = "", selected = "", query = "";
    private double panX = 24, panY = 28, zoom = 1;
    private final YzuiScroll detailMotion = new YzuiScroll();
    private final YzuiScroll advancementMotion = new YzuiScroll();
    private int detailMax, advancementMax, canvasWidth, detailX, contentY = 76, detailHeight;
    private boolean dragging;
    private boolean focusedInitially;
    private TransparentButton claimButton, trackButton;

    public GuideBookScreen() {
        super(GuideBookHud.text("title"));
    }

    public void stateUpdated() {
        rebuildWidgets();
    }

    private List<String> routes() {
        List<String> result = new ArrayList<>(GuideBookClient.definitions().routes.keySet());
        result.sort(Comparator.comparingInt(id -> GuideDefinitions.integer(GuideBookClient.definitions().routes.get(id),
                "order", 0, -1_000_000, 1_000_000)));
        result.add(ADVANCEMENTS);
        return result;
    }

    @Override
    protected void init() {
        var routes = routes();
        if (!routes.contains(route)) {
            var current = GuideBookClient.current();
            route = current == null ? routes.getFirst() : current.route();
        }
        int detailWidth = Math.min(260, Math.max(140, width / 3));
        detailX = width - detailWidth - 12;
        canvasWidth = Math.max(50, detailX - 24);
        detailHeight = Math.max(40, height - contentY - 52);
        if (!focusedInitially && GuideBookClient.current() != null) {
            var current = GuideBookClient.current();
            route = current.route();
            selected = current.id();
            layout();
            centerOn(selected);
            focusedInitially = true;
        } else
            layout();
        addRenderableWidget(new TransparentButton(12, 36, 26, 24, Component.translatable("gui.recipebook.previous_page"),
                () -> changeRoute(-1)).setIcon(MdiIcon.CHEVRON_LEFT));
        Component routeTitle = route.equals(ADVANCEMENTS) ? GuideBookHud.text("other_advancements")
                : GuideDefinitions.text(GuideBookClient.definitions().routes.get(route).get("title"));
        addRenderableWidget(
                new TransparentButton(42, 36, Math.max(50, canvasWidth - 60), 24, routeTitle, () -> changeRoute(1))
                        .setRippleKey(routePress));
        addRenderableWidget(
                new TransparentButton(12 + canvasWidth - 26, 36, 26, 24, Component.translatable("gui.recipebook.next_page"),
                () -> changeRoute(1)).setIcon(MdiIcon.CHEVRON_RIGHT));
        var search = new YzuiSearchBox(font, detailX, 36, detailWidth, 24, GuideBookHud.text("search"));
        search.setMaxLength(100);
        search.setValue(query);
        search.setResponder(value -> {
            query = value.toLowerCase(Locale.ROOT);
            advancementMotion.jump(0);
            if (!query.isEmpty())
                positions.keySet().stream().filter(this::visible).findFirst().ifPresent(id -> {
                    selected = id;
                    detailMotion.jump(0);
                    centerOn(id);
                });
        });
        addRenderableWidget(search);
        addRenderableWidget(
                new TransparentButton(width - 90, 8, 78, 20, Component.translatable("gui.done"), this::onClose));
        long pending = GuideBookClient.definitions().nodes.keySet().stream().filter(GuideBookClient::pending).count();
        var pendingButton = new TransparentButton(Math.max(140, width / 2 - 40), 8, 80, 20,
                GuideBookHud.text("pending_count", pending), () -> {
                    GuideBookClient.definitions().nodes.keySet().stream().filter(GuideBookClient::pending).findFirst()
                            .ifPresent(id -> {
                                selected = id;
                                route = GuideBookClient.definitions().nodes.get(id).route();
                                layout();
                                centerOn(id);
                                rebuildWidgets();
                            });
                });
        pendingButton.active = pending > 0;
        addRenderableWidget(pendingButton);
        addRenderableWidget(new TransparentButton(12, height - 36, 76, 24, GuideBookHud.text("center"), () -> {
            panX = 24;
            panY = 28;
            zoom = 1;
        }));
        addRenderableWidget(new TransparentButton(94, height - 36, Math.max(30, Math.min(100, canvasWidth - 82)), 24,
                GuideBookHud.text("auto_track"), () -> GuideBookClient.request("track", "")));
        trackButton = new TransparentButton(detailX, height - 36, detailWidth / 2 - 3, 24, GuideBookHud.text("track"),
                () -> GuideBookClient.request("track", selected));
        claimButton = new TransparentButton(detailX + detailWidth / 2 + 3, height - 36, detailWidth / 2 - 3, 24,
                GuideBookHud.text("claim"), () -> GuideBookClient.request("claim", selected));
        addRenderableWidget(trackButton);
        addRenderableWidget(claimButton);
    }

    private void centerOn(String id) {
        Point point = positions.get(id);
        if (point == null)
            return;
        panX = canvasWidth / 2.0 - point.x * zoom - 14 * zoom;
        panY = detailHeight / 2.0 - point.y * zoom - 14 * zoom;
    }

    private void changeRoute(int delta) {
        var routes = routes();
        route = routes.get(Math.floorMod(routes.indexOf(route) + delta, routes.size()));
        selected = "";
        panX = 24;
        panY = 28;
        detailMotion.jump(0);
        advancementMotion.jump(0);
        rebuildWidgets();
    }

    private void layout() {
        positions.clear();
        Map<String, Integer> depth = new HashMap<>(), rows = new HashMap<>();
        for (String id : GuideBookClient.definitions().graph.topologicalOrder()) {
            var node = GuideBookClient.definitions().nodes.get(id);
            int level = 0;
            for (String parent : node.parents().references())
                level = Math.max(level, depth.get(parent) + 1);
            depth.put(id, level);
            if (node.route().equals(route)) {
                String key = node.route() + ":" + level;
                int row = rows.getOrDefault(key, 0);
                rows.put(key, row + 1);
                positions.put(id, new Point(level * 104, row * 78));
            }
        }
        int origin = positions.values().stream().mapToInt(Point::x).min().orElse(0);
        positions.replaceAll((id, point) -> new Point(point.x - origin, point.y));
    }

    private boolean visible(String id) {
        var node = GuideBookClient.definitions().nodes.get(id);
        return query.isEmpty() || node.title().getString().toLowerCase(Locale.ROOT).contains(query)
                || id.toLowerCase(Locale.ROOT).contains(query);
    }

    private int px(Point point) {
        return 12 + (int) Math.round(panX + point.x * zoom);
    }

    private int py(Point point) {
        return contentY + (int) Math.round(panY + point.y * zoom);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        claimButton.active = GuideBookClient.pending(selected);
        trackButton.active = GuideBookClient.definitions().nodes.containsKey(selected);
        YzuiTheme.backdrop(g);
        YzuiTheme.card(g, 12, contentY, canvasWidth, detailHeight);
        YzuiTheme.card(g, detailX, contentY, width - detailX - 12, detailHeight);
        g.text(font, title, 12, 12, YzuiTheme.text(), false);
        if (!GuideBookClient.ready())
            g.text(font, GuideBookHud.text("loading"), 24, contentY + 20, YzuiTheme.textMuted(), false);
        else if (route.equals(ADVANCEMENTS))
            drawAdvancements(g);
        else
            drawGraph(g, mouseX, mouseY);
        drawDetails(g);
        super.extractRenderState(g, mouseX, mouseY, partialTick);
    }

    private void drawGraph(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        g.enableScissor(12, contentY, 12 + canvasWidth, contentY + detailHeight);
        for (var entry : positions.entrySet()) {
            String id = entry.getKey();
            if (!visible(id))
                continue;
            var node = GuideBookClient.definitions().nodes.get(id);
            Point destination = entry.getValue();
            int x = px(destination) + (int) (14 * zoom), y = py(destination) + (int) (14 * zoom);
            for (String parent : node.parents().references())
                if (positions.containsKey(parent) && visible(parent)) {
                    Point source = positions.get(parent);
                    int sx = px(source) + (int) (14 * zoom), sy = py(source) + (int) (14 * zoom), mid = (x + sx) / 2;
                    int color = GuideBookClient.progress().node(parent).completed() ? YzuiTheme.success()
                            : YzuiTheme.outlineVariant();
                    g.fill(sx, sy, mid + 1, sy + 1, color);
                    g.fill(mid, Math.min(sy, y), mid + 1, Math.max(sy, y) + 1, color);
                    g.fill(mid, y, x, y + 1, color);
                }
        }
        for (var entry : positions.entrySet()) {
            String id = entry.getKey();
            if (!visible(id))
                continue;
            var node = GuideBookClient.definitions().nodes.get(id);
            int x = px(entry.getValue()), y = py(entry.getValue()), size = Math.max(14, (int) (28 * zoom));
            var progress = GuideBookClient.progress().node(id);
            boolean unlocked = GuideBookClient.definitions().graph.isUnlocked(id,
                    parent -> GuideBookClient.progress().node(parent).completed());
            RoundedRect.fill(g, x, y, size, size, 5, progress.completed() ? YzuiTheme.success()
                    : unlocked ? YzuiTheme.primaryContainer() : YzuiTheme.slot());
            if (id.equals(pressedNode))
                YzuiRipple.draw(g, nodePress, x, y, size, size, 5, 5, YzuiTheme.text(), 1f);
            if (selected.equals(id) || GuideBookClient.tracked().equals(id))
                YzuiTheme.border(g, x - 2, y - 2, size + 4, size + 4, 6, YzuiTheme.primary());
            g.pose().pushMatrix();
            g.pose().translate(x + 6 * (float) zoom, y + 6 * (float) zoom);
            g.pose().scale((float) zoom, (float) zoom);
            g.item(GuideBookClient.icon(node), 0, 0);
            g.pose().popMatrix();
            YzuiTheme.label(g, font, node.title(), x - 28, y + size + 5, size + 56, YzuiTheme.text(), true);
            if (GuideBookClient.pending(id))
                g.fill(x + size - 4, y - 3, x + size + 3, y + 4, YzuiTheme.error());
            if (mouseX >= 12 && mouseX <= 12 + canvasWidth && mouseY >= contentY && mouseY <= contentY + detailHeight
                    && mouseX >= x && mouseX <= x + size && mouseY >= y && mouseY <= y + size)
                g.setTooltipForNextFrame(font, List.of(node.title(), node.description()), Optional.empty(), mouseX,
                        mouseY);
        }
        if (positions.isEmpty())
            g.text(font, GuideBookHud.text("empty"), 24, contentY + 20, YzuiTheme.textMuted(), false);
        g.disableScissor();
    }

    private void drawAdvancements(GuiGraphicsExtractor g) {
        g.enableScissor(12, contentY, 12 + canvasWidth, contentY + detailHeight);
        int advancementScroll = (int) Math.round(advancementMotion.sample(advancementMax));
        int y = contentY + 12 - advancementScroll;
        for (JsonElement value : GuideBookClient.advancements()) {
            JsonObject entry = value.getAsJsonObject();
            Component title = GuideDefinitions.text(entry.get("title"));
            if (!query.isEmpty() && !title.getString().toLowerCase(Locale.ROOT).contains(query))
                continue;
            YzuiTheme.label(g, font, title, 26, y, canvasWidth - 28,
                    entry.get("completed").getAsBoolean() ? YzuiTheme.success() : YzuiTheme.text(), false);
            YzuiTheme.wrapped(g, font, GuideDefinitions.text(entry.get("description")), 26, y + 14, canvasWidth - 28, 2,
                    YzuiTheme.textMuted());
            y += 49;
        }
        advancementMax = Math.max(0, y + advancementScroll + 12 - contentY - detailHeight);
        g.disableScissor();
    }

    private int lines(GuiGraphicsExtractor g, Component text, int y, int color) {
        return lines(g, text, y, color, 0);
    }

    private int lines(GuiGraphicsExtractor g, Component text, int y, int color, int indent) {
        for (var line : font.split(text, Math.max(1, width - detailX - 40 - indent))) {
            g.text(font, line, detailX + 12 + indent, y, color, false);
            y += 12;
        }
        return y + 6;
    }

    private void drawDetails(GuiGraphicsExtractor g) {
        references.clear();
        var node = GuideBookClient.definitions().nodes.get(selected);
        if (node == null) {
            YzuiTheme.wrapped(g, font, GuideBookHud.text("select_hint"), detailX + 12, contentY + 16,
                    width - detailX - 36, 4, YzuiTheme.textMuted());
            return;
        }
        g.enableScissor(detailX, contentY, width - 12, contentY + detailHeight);
        int detailScroll = (int) Math.round(detailMotion.sample(detailMax));
        int y = contentY + 12 - detailScroll;
        y = lines(g, node.title(), y, YzuiTheme.text());
        var state = GuideBookClient.progress().node(selected);
        y = lines(g, GuideBookHud.text(state.completed() ? "completed" : "incomplete"), y,
                state.completed() ? YzuiTheme.success() : YzuiTheme.textMuted());
        y = lines(g, node.description(), y, YzuiTheme.text());
        for (var group : node.parents().groups()) {
            String parents = String.join(" / ",
                    group.stream().map(id -> GuideBookClient.definitions().nodes.get(id).title().getString()).toList());
            y = lines(g, GuideBookHud.text("prerequisite", parents), y, YzuiTheme.textMuted());
        }
        for (var criterion : node.criteria().entrySet()) {
            var icon = state.achievedCriteria().contains(criterion.getKey()) ? MdiIcon.CHECK : MdiIcon.CIRCLE;
            icon.render(g, detailX + 12, y, 9, YzuiTheme.textMuted());
            y = lines(g, conditionText(criterion.getValue()), y, YzuiTheme.textMuted(), 12);
        }
        // 自动经验不属于手动奖励预览。
        if (!node.rewards().isEmpty())
            y = lines(g, GuideBookHud.text("rewards"), y, YzuiTheme.text());
        for (JsonObject reward : node.rewards()) {
            String label = switch (GuideDefinitions.string(reward, "type")) {
                case "item" -> {
                    var item = BuiltInRegistries.ITEM.getValue(Identifier.parse(GuideDefinitions.string(reward, "id")));
                    yield new ItemStack(item).getHoverName().getString() + " ×"
                            + GuideDefinitions.integer(reward, "count", 1, 1, 256);
                }
                case "levels" ->
                    GuideBookHud.text("levels", GuideDefinitions.integer(reward, "amount", 1, 1, 100)).getString();
                case "effect" -> GuideBookHud.text("effect_duration",
                        BuiltInRegistries.MOB_EFFECT.getValue(Identifier.parse(GuideDefinitions.string(reward, "id")))
                                .getDisplayName(),
                        GuideDefinitions.integer(reward, "duration", 1200, 1, 72_000) / 20).getString();
                default -> "";
            };
            y = lines(g, Component.literal(label), y, YzuiTheme.textMuted());
        }
        for (JsonObject reference : node.references()) {
            String type = GuideDefinitions.string(reference, "type");
            String label = reference.has("title") ? reference.get("title").getAsString()
                    : GuideBookHud.text("reference." + type).getString();
            int start = y;
            MdiIcon.OPEN_IN_NEW.render(g, detailX + 12, y, 9, YzuiTheme.primary());
            y = lines(g, Component.literal(label), y, YzuiTheme.primary(), 12);
            if (type.equals("image") && reference.has("url")) {
                var image = GuideBookImages.get(reference.get("url").getAsString());
                if (image != null) {
                    int imageWidth = width - detailX - 36,
                            imageHeight = Math.min(160, Math.max(1, image.height() * imageWidth / image.width()));
                    g.blit(RenderPipelines.GUI_TEXTURED, image.texture(), detailX + 12, y, 0, 0, imageWidth,
                            imageHeight, image.width(), image.height(), image.width(), image.height());
                    y += imageHeight + 8;
                }
            }
            references.add(new Hit(detailX + 12, start, width - detailX - 36, y - start, reference));
        }
        detailMax = Math.max(0, y + detailScroll + 12 - contentY - detailHeight);
        g.disableScissor();
    }

    private static Component conditionText(JsonObject condition) {
        if (condition.has("title"))
            return GuideDefinitions.text(condition.get("title"));
        String type = GuideDefinitions.string(condition, "type");
        if (type.equals("minecraft:inventory") && condition.has("item"))
            return GuideBookHud.text("condition.inventory",
                    new ItemStack(
                            BuiltInRegistries.ITEM.getValue(Identifier.parse(condition.get("item").getAsString())))
                            .getHoverName(),
                    GuideDefinitions.integer(condition, "count", 1, 1, 1_000_000));
        if (type.equals("minecraft:statistic"))
            return GuideBookHud.text("condition.statistic",
                    GuideDefinitions.integer(condition, "count", 1, 1, Integer.MAX_VALUE));
        return GuideBookHud.text("condition." + switch (type) {
            case "minecraft:inventory" -> "tag";
            case "minecraft:advancement" -> "advancement";
            case "minecraft:dimension" -> "dimension";
            default -> "target";
        });
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (super.mouseClicked(event, doubleClick))
            return true;
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT || event.y() < contentY
                || event.y() > contentY + detailHeight)
            return false;
        if (event.x() >= detailX) {
            for (Hit hit : references)
                if (event.x() >= hit.x && event.x() < hit.x + hit.width && event.y() >= hit.y
                        && event.y() < hit.y + hit.height) {
                    var reference = hit.reference;
                    if (GuideDefinitions.string(reference, "type").equals("recipe")) {
                        ItemStack stack = new ItemStack(BuiltInRegistries.ITEM
                                .getValue(Identifier.parse(GuideDefinitions.string(reference, "item"))));
                        GuideBookJeiPlugin.show(stack);
                    } else if (reference.has("url"))
                        ConfirmLinkScreen.confirmLinkNow(this, URI.create(reference.get("url").getAsString()));
                    return true;
                }
            return false;
        }
        if (event.x() < 12 || event.x() > canvasWidth + 12 || route.equals(ADVANCEMENTS))
            return false;
        int size = Math.max(14, (int) (28 * zoom));
        for (var entry : positions.entrySet())
            if (visible(entry.getKey()) && event.x() >= px(entry.getValue()) && event.x() <= px(entry.getValue()) + size
                    && event.y() >= py(entry.getValue()) && event.y() <= py(entry.getValue()) + size) {
                selected = entry.getKey();
                pressedNode = selected;
                YzuiRipple.press(nodePress, event.x() - px(entry.getValue()), event.y() - py(entry.getValue()), size, size);
                detailMotion.jump(0);
                rebuildWidgets();
                return true;
            }
        dragging = true;
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragging) {
            panX += dx;
            panY += dy;
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        dragging = false;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double horizontal, double vertical) {
        if (y < contentY || y > contentY + detailHeight)
            return super.mouseScrolled(x, y, horizontal, vertical);
        if (x >= detailX)
            detailMotion.by(-vertical * 24, detailMax);
        else if (route.equals(ADVANCEMENTS))
            advancementMotion.by(-vertical * 36, advancementMax);
        else {
            double next = Math.clamp(zoom * Math.pow(1.15, vertical), 0.5, 2.0);
            panX = x - 12 - (x - 12 - panX) * next / zoom;
            panY = y - contentY - (y - contentY - panY) * next / zoom;
            zoom = next;
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (super.keyPressed(event))
            return true;
        if (event.key() == InputConstants.KEY_LEFT || event.key() == InputConstants.KEY_RIGHT) {
            var ids = positions.keySet().stream().filter(this::visible).toList();
            if (ids.isEmpty())
                return false;
            int index = Math.max(0, ids.indexOf(selected));
            selected = ids.get(Math.floorMod(index + (event.key() == InputConstants.KEY_RIGHT ? 1 : -1), ids.size()));
            detailMotion.jump(0);
            rebuildWidgets();
            return true;
        }
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
