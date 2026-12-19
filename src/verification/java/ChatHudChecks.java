
import java.util.*;
import java.util.function.Consumer;
import com.mojang.brigadier.*;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.*;
import com.mojang.brigadier.context.StringRange;
import com.mojang.brigadier.suggestion.*;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.*;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.client.gui.components.ChatComponent;
import net.minecraft.client.multiplayer.chat.GuiMessageTag;
import net.minecraft.client.multiplayer.chat.GuiMessageSource;
import org.jspecify.annotations.NonNull;
import org.joml.Matrix3x2f;
import top.csituka.youzaiworldcore.client.chat.*;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import top.csituka.youzaiworldcore.chat.*;

public final class ChatHudChecks {
  static int checks;

  static void check(boolean ok, String why) {
    checks++;
    if (!ok)
      throw new AssertionError(why);
  }

  static LiteralArgumentBuilder<Object> lit(String s) {
    return LiteralArgumentBuilder.literal(s);
  }

  static RequiredArgumentBuilder<Object, String> arg(String s) {
    return RequiredArgumentBuilder.argument(s, StringArgumentType.string());
  }

  static void layouts() {
    for (int[] size : List.of(new int[] { 213, 120 }, new int[] { 320, 180 }, new int[] { 427, 240 },
        new int[] { 640, 360 }, new int[] { 960, 540 }, new int[] { 1600, 450 }))
      for (int w : List.of(160, 300, 1200))
        for (int h : List.of(120, 180, 900))
          for (int x : List.of(-400, 8, 900))
            for (int y : List.of(-100, 8, 500))
              for (boolean focus : List.of(false, true)) {
                var l = YzuiChatLayout.at(size[0], size[1], x, y, w, h, focus);
                check(l.x() >= 0 && l.y() >= 0 && l.x() + l.width() <= size[0] && l.y() + l.height() <= size[1],
                    "移动/缩放后面板不越界");
                check(l.textX() + l.textWidth() <= l.x() + l.width(), "输入和消息等宽");
                check(!focus || l.fieldY() + 22 <= l.y() + l.height(), "小窗口保留输入框");
                int rows = l.suggestionLimit() * 12;
                var dock = l.dock(rows);
                check(dock.x() >= 0 && dock.x() + dock.width() <= size[0], "左右停靠或内部补全不越界");
                check(dock.y() + rows <= l.fieldY(), "补全不遮住输入框");
                check(dock.descriptionHeight() == 0 || dock.descriptionY() + dock.descriptionHeight() <= l.fieldY(),
                    "用途说明保留输入可达");
              }
  }

  @SuppressWarnings("null")
  static Component message(boolean whisper, String text) {
    return Component.translatable("%s >> %s",
        ChatMessageStyle.playerHeader(whisper, Component.literal("Alex"), 4, Component.empty()),
        Component.literal(text));
  }

  @SuppressWarnings("null")
  static GuiMessage gui(Component text) {
    return new GuiMessage(1, text, null, GuiMessageSource.PLAYER, null);
  }

  static void history() {
    var history = new ChatHudHistory(2000);
    var originals = new ArrayList<GuiMessage>();
    for (int i = 0; i < 2005; i++) {
      var m = gui(message(false, "hello " + i));
      originals.add(m);
      history.observe(m, 1000 + i, true);
    }
    check(history.size() == 2000 && !history.contains(originals.getFirst()) && history.contains(originals.getLast()),
        "原始历史上限2000且淘汰最早消息");
    check(history.unread(ChatHudHistory.Group.CHAT, e -> true) == 2000, "全部原始消息分别统计未读");
    history.clear();
    check(history.size() == 0, "断线清空会话历史");
    var a = gui(message(false, "same"));
    var b = gui(message(false, "same"));
    history.observe(a, 1000, true);
    history.observe(b, 1001, true);
    check(history.size() == 2, "内容相等仍保留两个原始消息身份");
    var first = gui(a.content());
    var merged = gui(a.content());
    history.link(a, first, null);
    history.link(b, merged, first);
    check(history.get(merged).original == b && history.get(merged).time == 1001, "显示副本关联原文和原始时间");
    check(history.seen(merged) && history.unread(ChatHudHistory.Group.ALL, e -> true) == 0, "合并行已读覆盖所有原始副本");
    check(!history.seen(merged), "逐帧已读状态不会反复变更");
    history.hide(merged);
    check(history.get(a).hidden && history.get(b).hidden && history.size() == 2, "本机隐藏保留原始历史");
    history.replay();
    check(history.get(a).hidden, "切换标签重排保留隐藏状态");
    history.retain(List.of(b));
    check(history.size() == 1 && history.get(a) == null, "原版历史淘汰同步元数据");
    history.clear();
    var pm = gui(message(true, "private"));
    history.observe(pm, 2, true);
    check(history.unread(ChatHudHistory.Group.PRIVATE, e -> true) == 1
        && history.unread(ChatHudHistory.Group.CHAT, e -> true) == 0, "私信按结构分组");
    for (ChatMessageInfo.Kind k : ChatMessageInfo.Kind.values())
      check(Arrays.stream(ChatHudHistory.Group.values()).filter(g -> g != ChatHudHistory.Group.ALL && g.accepts(k))
          .count() == 1, "八类消息映射到唯一分组");
    check(ChatMessageInfo.inspect(Component.literal("[私信]|fake >> test")).kind() == ChatMessageInfo.Kind.GAME,
        "正文伪造标签不改变来源");
    check(ChatMessageInfo.inspect(message(true, "@Alex hi")).body().getString().equals("@Alex hi"), "结构化正文不含身份前缀");
    for (String s : List.of("@Alex hi", "hello @alex!", "(@Alex)", "@Alex"))
      check(ChatHudState.mentions(s, "Alex"), "识别完整玩家名提及");
    for (String s : List.of("@Alexis", "@Alex_2", "mail@Alex", "@Alex中文"))
      check(!ChatHudState.mentions(s, "Alex"), "名称边界避免误提醒");
  }

  @SuppressWarnings("null")
  static void displayedRetention() throws Exception {
    var state = ChatHudState.class.getDeclaredField("HISTORY");
    state.setAccessible(true);
    var history = (ChatHudHistory) state.get(null);
    history.clear();
    var old = gui(message(false, "old"));
    var recent = gui(message(false, "recent"));
    history.observe(old, 1, true);
    history.observe(recent, 2, true);
    var oldDisplay = gui(old.content());
    var newDisplay = gui(recent.content());
    history.link(old, oldDisplay, null);
    history.link(recent, newDisplay, null);
    var lines = new ArrayList<GuiMessage.Line>();
    lines.add(new GuiMessage.Line(newDisplay, FormattedCharSequence.forward("recent", Style.EMPTY), true));
    lines.add(new GuiMessage.Line(oldDisplay, FormattedCharSequence.forward("old", Style.EMPTY), true));
    var mixin = new top.csituka.youzaiworldcore.mixin.client.ChatComponentMixin() {
    };
    Class<?> type = top.csituka.youzaiworldcore.mixin.client.ChatComponentMixin.class;
    var raw = type.getDeclaredField("allMessages");
    raw.setAccessible(true);
    raw.set(mixin, List.of(recent));
    var visible = type.getDeclaredField("trimmedMessages");
    visible.setAccessible(true);
    visible.set(mixin, lines);
    var scroll = type.getDeclaredField("chatScrollbarPos");
    scroll.setAccessible(true);
    scroll.setInt(mixin, 1);
    var retain = type.getDeclaredMethod("youzaiworldcore$retainRepeatHistory", GuiMessage.class,
        org.spongepowered.asm.mixin.injection.callback.CallbackInfo.class);
    retain.setAccessible(true);
    retain.invoke(mixin, recent, null);
    check(lines.size() == 1 && lines.getFirst().parent() == newDisplay, "原始历史淘汰后同步清理显示行，分行容量不扩大历史上限");
    check(scroll.getInt(mixin) == 0, "清理显示行后滚动位置仍有效");
    history.clear();
  }

  @SuppressWarnings("null")
  static void highlight() {
    var id = UUID.randomUUID();
    var profile = net.minecraft.world.item.component.ResolvableProfile
        .createResolved(new com.mojang.authlib.GameProfile(id, "Alex"));
    var hover = new HoverEvent.ShowText(Component.literal("player details"));
    var avatar = Component
        .object(new net.minecraft.network.chat.contents.objects.PlayerSprite(profile, true), Component.empty())
        .withStyle(s -> s.withHoverEvent(hover));
    var click = new ClickEvent.SuggestCommand("/help");
    var source = Component.empty().append(avatar)
        .append(Component.literal("Alex >> 🙂 @Alex hi").withStyle(s -> s.withClickEvent(click)));
    var shown = ChatHudState.highlight(source, "Alex");
    check(shown.getString().equals(source.getString()), "高亮保留头像对象和原始纯文本");
    StringBuilder highlighted = new StringBuilder();
    boolean[] sprite = { false };
    shown.visit((style, text) -> {
      if (style.getFont() instanceof FontDescription.PlayerSprite face) {
        sprite[0] = face.profile().partialProfile().id().equals(id)
            && Objects.requireNonNull(style.getHoverEvent()).equals(hover);
      } else if (style.isBold()) {
        highlighted.append(text);
        check(Objects.requireNonNull(style.getClickEvent()).equals(click), "高亮保留正文点击事件");
      }
      return Optional.empty();
    }, Style.EMPTY);
    check(sprite[0] && highlighted.toString().equals("@Alex"), "头像占位与Unicode不偏移提及高亮范围");
  }

  @SuppressWarnings("null")
  static void help() {
    var strings = Map.of(CommandBranchHelp.PREFIX + "yzwc", "根命令",
        CommandBranchHelp.PREFIX + "yzwc.function.dynamic_lights", "本机动态光源",
        CommandBranchHelp.PREFIX + "yzwc.account.change_password", "修改密码", CommandBranchHelp.PREFIX + "time.set",
        "设置时间");
    Language.inject(new Language() {
      @SuppressWarnings("null")
      public @NonNull String getOrDefault(@NonNull String k, @NonNull String f) {
        return strings.getOrDefault(k, f);
      }

      public boolean has(@NonNull String k) {
        return strings.containsKey(k);
      }

      public boolean isDefaultRightToLeft() {
        return false;
      }

      public @NonNull FormattedCharSequence getVisualOrder(@NonNull FormattedText t) {
        return FormattedCharSequence.forward(t.getString(), Style.EMPTY);
      }
    });
    var dispatcher = new CommandDispatcher<Object>();
    dispatcher.register(lit("yzwc").then(lit("function").then(lit("dynamic_lights").then(arg("enabled"))))
        .then(lit("account").then(lit("change_password").then(arg("old").then(arg("new").then(arg("confirm")))))));
    dispatcher.register(lit("time").then(lit("set").then(arg("value"))));
    for (String input : List.of("/yzwc function d", "/yzwc function dynamic_lights t",
        "/yzwc account change_password \"hidden old password\" \"hidden new password\" conf")) {
      var reader = new StringReader(input);
      reader.skip();
      var parsed = dispatcher.parse(reader, new Object());
      int start = input.lastIndexOf(' ') + 1;
      String suggestion = input.contains("function d") && !input.contains("lights") ? "dynamic_lights"
          : input.contains("function") ? "true" : "confirm";
      var s = new Suggestion(StringRange.between(start, input.length()), suggestion);
      String path = CommandBranchHelp.path(parsed, s);
      check(!path.contains("hidden") && !path.contains("password\""), "路径不包含凭据或参数内容");
      check(path.equals(input.contains("function") ? "yzwc.function.dynamic_lights" : "yzwc.account.change_password"),
          "从实际节点解析完整分支：" + path);
      check(CommandBranchHelp.enrich(parsed, List.of(s)).getFirst().getTooltip() != null, "自动补充用途");
    }
    var s = new Suggestion(StringRange.at(0), "time", Component.literal("服务器提供的说明"));
    check(CommandBranchHelp.enrich(null, List.of(s)).getFirst() == s, "原生 tooltip 优先且保留对象");
    var integer = new IntegerSuggestion(StringRange.at(0), 12);
    @SuppressWarnings("null")
    var enriched = CommandBranchHelp.enrich(null, List.of(integer)).getFirst();
    check(enriched instanceof IntegerSuggestion && ((IntegerSuggestion) enriched).getValue() == 12, "整数补全不变成字典排序");
    check(CommandBranchHelp.description("yzwc.function.dynamic_lights.true").getString().equals("本机动态光源"), "参数回退到最近分支");
    check(CommandBranchHelp.description("minecraft:time.set").getString().equals("设置时间"), "原版命名空间别名同样显示说明");
    check(CommandBranchHelp.description("unknown")
        .getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents, "未知命令有明确缺省说明");
  }

  static void adapter() throws Exception {
    class Access implements ChatComponent.ChatGraphicsAccess {
      Matrix3x2f pose = new Matrix3x2f();
      int fills, tags, icons;
      FormattedCharSequence text;

      public void updatePose(@NonNull Consumer<Matrix3x2f> f) {
        f.accept(pose);
      }

      public void fill(int a, int b, int c, int d, int color) {
        fills++;
      }

      public boolean handleMessage(int top, float opacity, @NonNull FormattedCharSequence message) {
        text = message;
        return true;
      }

      public void handleTag(int a, int b, int c, int d, float opacity, @NonNull GuiMessageTag tag) {
        tags++;
      }

      public void handleTagIcon(int l, int b, boolean visible, @NonNull GuiMessageTag t,
          GuiMessageTag.@NonNull Icon i) {
        icons++;
      }
    }
    Class<?> type = Class.forName("top.csituka.youzaiworldcore.client.chat.YzuiChatRenderer$ThemedAccess");
    var ctor = type.getDeclaredConstructors()[0];
    ctor.setAccessible(true);
    var l = YzuiChatLayout.of(640, 360, 320);
    for (float scale : List.of(.25f, .5f, 1f)) {
      var original = new Access();
      var themed = Objects.requireNonNull((ChatComponent.ChatGraphicsAccess) ctor.newInstance(original, l, scale));
      themed.updatePose(pose -> {
        pose.scale(scale, scale);
        pose.translate(4, 0);
      });
      check(Math.abs(original.pose.m20() - l.textX()) < .001, "显示和点击采集共享物理坐标");
      themed.fill(-4, 0, 100, 9, 0xff000000);
      themed.fill(100, 0, 102, 9, 0xff777777);
      check(original.fills == 1, "统一底板不叠画，保留滚动条");
      Style style = Style.EMPTY.withColor(0xff5555).withInsertion("insert text")
          .withClickEvent(new ClickEvent.SuggestCommand("/help"));
      check(themed.handleMessage(20, .5f, FormattedCharSequence.forward("A", style)), "保留原版悬停结果");
      original.text.accept((index, s, cp) -> {
        check(
            Objects.requireNonNull(s.getClickEvent()).equals(style.getClickEvent())
                && Objects.requireNonNull(s.getInsertion()).equals(style.getInsertion()) && s.getShadowColor() != null,
            "颜色转换保留交互并提供透景字形阴影");
        return true;
      });
      var tag = GuiMessageTag.chatModified("original");
      themed.handleTag(0, 0, 1, 9, 1, tag);
      themed.handleTagIcon(0, 0, true, tag, GuiMessageTag.Icon.CHAT_MODIFIED);
      check(original.tags == 1 && original.icons == 1, "标记与图标仍由原版处理");
    }
    check(YzuiChatRenderer.fade(0) == 1 && YzuiChatRenderer.fade(180) == 1 && YzuiChatRenderer.fade(190) > 0
        && YzuiChatRenderer.fade(200) == 0, "与原版一致的消息寿命");
  }

  public static void main(String[] args) throws Exception {
    net.minecraft.SharedConstants.tryDetectVersion();
    net.minecraft.server.Bootstrap.bootStrap();
    layouts();
    history();
    displayedRetention();
    highlight();
    help();
    adapter();
    System.out.println("聊天 HUD 与命令用途回归通过：" + checks + " 项断言。");
  }
}
