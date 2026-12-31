package top.csituka.youzaiworldcore.client.netmusic;

import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.FabricClientCommandSource;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.argument;
import static net.fabricmc.fabric.api.client.command.v2.ClientCommands.literal;

/** 本机凭据、音量和网易云资料命令。共享状态指令由服务端解析、验证和执行。 */
@SuppressWarnings("null")
public final class NetMusicClientCommand {
    private static final Pattern SECRET = Pattern.compile(
            "(?:yzwc\\s+)?netmusic\\s+chkszapi\\s+set(?:\\s+(.*))?", Pattern.DOTALL);

    @FunctionalInterface
    private interface Action {
        void run(Minecraft minecraft);
    }

    private NetMusicClientCommand() {
    }

    static void register() {
        ClientCommandRegistrationCallback.EVENT.register((dispatcher, _) -> {
            dispatcher.register(root(true));
            dispatcher.register(literal("yzwc").then(root(true)));
        });
    }

    /** 将本机命令补到原版已有的同名服务端命令根。 */
    public static void addCompletionNodes(CommandDispatcher<FabricClientCommandSource> dispatcher) {
        dispatcher.register(root(false));
        dispatcher.register(literal("yzwc").then(root(false)));
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> root(boolean forward) {
        var root = literal("netmusic")
                .then(account())
                .then(add())
                .then(literal("search").executes(c -> usage(c.getSource(), "search <关键词>"))
                        .then(text("关键词").executes(c -> local(c.getSource(), mc -> search(mc,
                                StringArgumentType.getString(c, "关键词"))))))
                .then(literal("volume").executes(c -> usage(c.getSource(), "volume <音量百分比 0-100>"))
                        .then(argument("音量", IntegerArgumentType.integer(0, 100)).executes(c -> local(c.getSource(), mc -> {
                            int volume = IntegerArgumentType.getInteger(c, "音量");
                            NetMusicClientConfig.setVolume(volume);
                            NetMusicClient.message(mc, "音量已设为 " + volume + "%");
                        }))))
                .then(chksz());
        if (forward) {
            for (String word : List.of("scope", "room", "list", "history", "remove", "status", "play", "pause",
                    "next", "progress", "share", "off", "on", "mgr")) {
                root.then(literal(word).then(text("服务端参数")));
            }
        }
        return root;
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> account() {
        return literal("account").executes(c -> local(c.getSource(), NetMusicClientCommand::accountStatus))
                .then(literal("login").executes(c -> local(c.getSource(), NetMusicClient::login)))
                .then(literal("logout").executes(c -> local(c.getSource(), NetMusicClient::logout)))
                .then(literal("favorite").executes(c -> local(c.getSource(), mc -> favorites(mc, 1)))
                        .then(literal("page").executes(c -> usage(c.getSource(), "account favorite page <页码>"))
                                .then(argument("页码", IntegerArgumentType.integer(1)).executes(c ->
                                        local(c.getSource(), mc -> favorites(mc, IntegerArgumentType.getInteger(c, "页码")))))));
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> add() {
        return literal("add").executes(c -> usage(c.getSource(), "add songid <歌曲ID> | playlist <歌单ID> [起始 终止]"))
                .then(literal("songid").executes(c -> usage(c.getSource(), "add songid <歌曲ID>"))
                        .then(argument("歌曲ID", LongArgumentType.longArg(1)).executes(c -> local(c.getSource(), mc -> {
                            long id = LongArgumentType.getLong(c, "歌曲ID");
                            String cookie = NetMusicClientConfig.cookie();
                            NetMusicClient.add(mc, () -> List.of(NeteaseMusicApi.song(id, cookie)));
                        }))))
                .then(literal("playlist").executes(c -> usage(c.getSource(), "add playlist <歌单ID> [起始 终止]"))
                        .then(argument("歌单ID", LongArgumentType.longArg(1))
                                .executes(c -> local(c.getSource(), mc -> playlist(mc, LongArgumentType.getLong(c, "歌单ID"),
                                        1, Integer.MAX_VALUE)))
                                .then(argument("起始序号", IntegerArgumentType.integer(1))
                                        .executes(c -> usage(c.getSource(), "add playlist <歌单ID> <起始序号> <终止序号>"))
                                        .then(argument("终止序号", IntegerArgumentType.integer(1)).executes(c -> local(c.getSource(),
                                                mc -> playlist(mc, LongArgumentType.getLong(c, "歌单ID"),
                                                        IntegerArgumentType.getInteger(c, "起始序号"),
                                                        IntegerArgumentType.getInteger(c, "终止序号"))))))));
    }

    private static LiteralArgumentBuilder<FabricClientCommandSource> chksz() {
        return literal("chkszapi").executes(c -> usage(c.getSource(), "chkszapi set|unset|status"))
                .then(literal("set").executes(c -> usage(c.getSource(), "chkszapi set <API密钥>"))
                        .then(text("API密钥").executes(c -> usage(c.getSource(), "chkszapi set <API密钥>"))))
                .then(literal("unset").executes(c -> local(c.getSource(), mc -> {
                    NetMusicClientConfig.setKey("");
                    NetMusicClient.message(mc, "已清除本机 ChKSz API 密钥");
                })))
                .then(literal("status").executes(c -> local(c.getSource(),
                        mc -> NetMusicClient.message(mc, ChkszMusicApi.status()))));
    }

    /** 判断这条命令是否含本机密钥，供聊天历史过滤。 */
    public static boolean isSecretChat(String input) {
        return input.startsWith("/") && isSecretCommand(input.substring(1));
    }

    /** 补全上下文中的命令可能已去掉前导斜杠。 */
    public static boolean isSecretCommand(String command) {
        return SECRET.matcher(command.strip()).matches();
    }

    /** 在 Fabric 记录原始命令或发送数据包前处理密钥。点击聊天消息不能设置密钥。 */
    public static boolean handleSecretCommand(String command, FabricClientCommandSource source, boolean attended) {
        Matcher matcher = SECRET.matcher(command.strip());
        if (!matcher.matches()) return false;
        if (!attended) {
            source.sendError(Component.literal("请在聊天输入框手动设置 ChKSz API 密钥"));
            return true;
        }
        String key = matcher.group(1);
        if (key == null) {
            usage(source, "chkszapi set <API密钥>");
        } else if (!ChkszMusicApi.validKey(key)) {
            source.sendError(Component.literal("ChKSz API 密钥格式错误，应以 chksz_ 开头"));
        } else {
            try {
                local(source, mc -> {
                    NetMusicClientConfig.setKey(key);
                    NetMusicClient.message(mc, "本机 ChKSz API 密钥已保存");
                });
            } catch (RuntimeException e) {
                source.sendError(Component.literal("无法保存本机 ChKSz API 密钥"));
            }
        }
        return true;
    }

    private static void accountStatus(Minecraft minecraft) {
        String cookie = NetMusicClientConfig.cookie();
        if (cookie.isEmpty()) {
            NetMusicClient.message(minecraft, "网易云账户未登录");
            return;
        }
        NetMusicClient.run(minecraft, () -> NeteaseMusicApi.account(cookie), (account, error) -> {
            if (!cookie.equals(NetMusicClientConfig.cookie())) return;
            NetMusicClient.message(minecraft, error != null ? error : (account == null
                    ? "网易云登录已失效，请登出后重新扫码" : "当前网易云账户：" + account.name() + " (" + account.id() + ")"));
        });
    }

    private static void search(Minecraft minecraft, String keyword) {
        String cookie = NetMusicClientConfig.cookie();
        NetMusicClient.run(minecraft, () -> NeteaseMusicApi.search(keyword, cookie), (tracks, error) -> {
            if (error != null) {
                NetMusicClient.message(minecraft, error);
            } else if (tracks == null || tracks.isEmpty()) {
                NetMusicClient.message(minecraft, "没有找到相关音乐");
            } else {
                line(minecraft, Component.literal("搜索结果"));
                for (int i = 0; i < tracks.size(); i++) {
                    line(minecraft, Component.literal("[" + (i + 1) + "] " + tracks.get(i).description()));
                }
            }
        });
    }

    private static void playlist(Minecraft minecraft, long id, int first, int last) {
        if (last < first) {
            NetMusicClient.message(minecraft, "终止序号不能小于起始序号");
            return;
        }
        String cookie = NetMusicClientConfig.cookie();
        NetMusicClient.add(minecraft, () -> NeteaseMusicApi.playlist(id, first - 1, last, cookie));
    }

    private static void favorites(Minecraft minecraft, int page) {
        String cookie = NetMusicClientConfig.cookie();
        if (cookie.isEmpty()) {
            NetMusicClient.message(minecraft, "请先登录网易云账户");
            return;
        }
        NetMusicClient.run(minecraft, () -> NeteaseMusicApi.favorites(page, cookie), (result, error) -> {
            if (!cookie.equals(NetMusicClientConfig.cookie())) return;
            if (error != null || result == null || result.tracks().isEmpty()) {
                NetMusicClient.message(minecraft, error != null ? error : result == null ? "请先登录网易云账户" : "这一页没有喜欢的歌曲");
                return;
            }
            line(minecraft, Component.literal("我喜欢的音乐 · 第 " + page + " 页"));
            line(minecraft, Component.literal("[#] 名称 - 作曲家 | 音乐ID | 时长"));
            for (int i = 0; i < result.tracks().size(); i++) {
                var track = result.tracks().get(i);
                line(minecraft, Component.literal("[" + (result.firstIndex() + i) + "] " + track.description() + " ")
                        .append(link("[+]", "/netmusic add songid " + track.id())));
            }
            if (page > 1 || result.more()) {
                var nav = Component.empty();
                if (page > 1) nav.append(link("[上一页]", "/netmusic account favorite page " + (page - 1))).append(" ");
                if (result.more()) nav.append(link("[下一页]", "/netmusic account favorite page " + (page + 1)));
                line(minecraft, nav);
            }
        });
    }

    private static void line(Minecraft minecraft, Component component) {
        minecraft.gui.hud.getChat().addClientSystemMessage(component);
    }

    private static Component link(String caption, String command) {
        return Component.literal(caption).withStyle(s -> s.withColor(ChatFormatting.GREEN)
                .withClickEvent(new ClickEvent.RunCommand(command)));
    }

    private static int local(FabricClientCommandSource source, Action action) {
        var state = NetMusicClient.state();
        if (state == null || !state.enabled()) {
            source.sendError(Component.literal("音乐模块尚未就绪或已被服务器禁用"));
            return 0;
        }
        if (!state.listening()) {
            source.sendError(Component.literal("你的音乐模块已关闭，请使用 /netmusic on"));
            return 0;
        }
        action.run(source.getClient());
        return 1;
    }

    private static int usage(FabricClientCommandSource source, String path) {
        source.sendError(Component.literal("用法：/netmusic " + path));
        return 0;
    }

    private static RequiredArgumentBuilder<FabricClientCommandSource, String> text(String name) {
        return argument(name, StringArgumentType.greedyString());
    }
}
