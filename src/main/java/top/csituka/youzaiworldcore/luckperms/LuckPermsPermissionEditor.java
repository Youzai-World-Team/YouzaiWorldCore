package top.csituka.youzaiworldcore.luckperms;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.function.BooleanSupplier;
import java.util.stream.Collectors;
import net.luckperms.api.LuckPerms;
import net.luckperms.api.context.Context;
import net.luckperms.api.model.data.NodeMap;
import net.luckperms.api.model.user.User;
import net.luckperms.api.model.user.UserManager;
import net.luckperms.api.node.Node;
import net.luckperms.api.node.NodeBuilder;
import net.luckperms.api.node.NodeType;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.players.PlayerList;
import top.csituka.youzaiworldcore.network.PermissionEditorRequestPayload;
import top.csituka.youzaiworldcore.network.PermissionEditorRequestPayload.Action;
import top.csituka.youzaiworldcore.network.PermissionEditorRequestPayload.Expiry;
import top.csituka.youzaiworldcore.network.PermissionEditorStatePayload;
import top.csituka.youzaiworldcore.network.PermissionEditorStatePayload.Entry;
import top.csituka.youzaiworldcore.network.PermissionEditorStatePayload.Result;
import top.csituka.youzaiworldcore.network.PermissionEditorStatePayload.Target;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 将权限编辑器的读写映射到可选的 LuckPerms API。只修改玩家持久保存的直接权限节点。 */
@SuppressWarnings("null")
public final class LuckPermsPermissionEditor {
    private static final DebugLogger.ModuleLogger LOG = DebugLogger.SERVER.module("PermissionEditor");

    private LuckPermsPermissionEditor() {
    }

    /** LuckPerms 已安装时检查 API 是否完成初始化。 */
    public static boolean available() {
        return LuckPermsHelper.getApi().isPresent();
    }

    /** 从服务端线程发起请求，并在异步加载后核验当前权限和条目版本。 */
    public static CompletableFuture<PermissionEditorStatePayload> execute(ServerPlayer actor,
            PermissionEditorRequestPayload request, BooleanSupplier authorized) {
        LuckPerms api = LuckPermsHelper.getApi().orElseThrow();
        UserManager users = api.getUserManager();
        var server = actor.level().getServer();
        PlayerList players = server.getPlayerList();
        String input = request.input().strip();
        if (request.action() == Action.FIND) {
            return find(users, players, input).thenApply(target -> target == null ? reply(request, Result.NOT_FOUND)
                    : new PermissionEditorStatePayload(request.requestId(), Result.OK, Optional.of(target), 0, 0, List.of()));
        }

        UUID target = request.target().orElseThrow();
        ServerPlayer online = players.getPlayer(target);
        User current = online == null ? null : users.getUser(target);
        CompletableFuture<User> loading;
        if (current != null) {
            loading = CompletableFuture.completedFuture(current);
        } else if (online != null) {
            loading = users.loadUser(target, online.getGameProfile().name());
        } else {
            loading = users.lookupUsername(target).thenCompose(name -> name == null
                    ? CompletableFuture.completedFuture(null) : users.loadUser(target, name));
        }

        return loading.thenComposeAsync(user -> {
            if (user == null) return done(request, Result.NOT_FOUND);
            CompletableFuture<PermissionEditorStatePayload> result;
            try {
                result = authorized.getAsBoolean()
                        ? operate(api, user, actor, request, input) : done(request, Result.DENIED);
            } catch (RuntimeException error) {
                result = CompletableFuture.failedFuture(error);
            }
            return result.whenCompleteAsync((state, error) -> {
                if (players.getPlayer(target) == null) users.cleanupUser(user);
            }, server);
        }, server);
    }

    private static CompletableFuture<Target> find(UserManager users, PlayerList players, String query) {
        UUID id = parseUuid(query);
        if (id != null) {
            ServerPlayer player = players.getPlayer(id);
            if (player != null) return CompletableFuture.completedFuture(target(player));
            return users.lookupUsername(id).thenApply(name -> name == null ? null : new Target(id, shorten(name, 64), false));
        }
        if (!query.matches("[A-Za-z0-9_]{1,16}")) return CompletableFuture.completedFuture(null);
        ServerPlayer player = players.getPlayerByName(query);
        if (player != null) return CompletableFuture.completedFuture(target(player));
        return users.lookupUniqueId(query).thenCompose(found -> found == null ? CompletableFuture.completedFuture(null)
                : users.lookupUsername(found).thenApply(name -> new Target(found,
                        shorten(name == null ? query : name, 64), false)));
    }

    private static UUID parseUuid(String value) {
        if (value.length() != 36) return null;
        try {
            return UUID.fromString(value);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static Target target(ServerPlayer player) {
        return new Target(player.getUUID(), shorten(player.getGameProfile().name(), 64), true);
    }

    private static CompletableFuture<PermissionEditorStatePayload> operate(LuckPerms api, User user, ServerPlayer actor,
            PermissionEditorRequestPayload request, String input) {
        boolean online = actor.level().getServer().getPlayerList().getPlayer(user.getUniqueId()) != null;
        String name = user.getUsername();
        Target target = new Target(user.getUniqueId(), name == null ? user.getUniqueId().toString() : shorten(name, 64), online);
        return switch (request.action()) {
            case LIST -> CompletableFuture.completedFuture(list(user, target, request, input));
            case CHECK -> CompletableFuture.completedFuture(check(api, user, target, request, input));
            case ADD, EDIT, REMOVE -> mutate(api, user, actor, request, input);
            case FIND -> done(request, Result.INVALID);
        };
    }

    private static PermissionEditorStatePayload list(User user, Target target,
            PermissionEditorRequestPayload request, String filter) {
        String term = filter.toLowerCase(Locale.ROOT);
        List<Entry> matches = user.data().toCollection().stream()
                .filter(LuckPermsPermissionEditor::directPermission)
                .filter(node -> node.getKey().toLowerCase(Locale.ROOT).contains(term))
                .map(LuckPermsPermissionEditor::entry)
                .sorted(Comparator.comparing(Entry::node).thenComparing(Entry::contexts)
                        .thenComparingLong(Entry::expiry).thenComparing(Entry::allowed).thenComparing(Entry::id))
                .toList();
        int limit = request.limit();
        int lastPage = Math.max(0, matches.size() - 1) / limit * limit;
        int offset = Math.min(request.offset() / limit * limit, lastPage);
        return new PermissionEditorStatePayload(request.requestId(), Result.OK, Optional.of(target), offset, matches.size(),
                matches.subList(offset, Math.min(matches.size(), offset + limit)));
    }

    private static PermissionEditorStatePayload check(LuckPerms api, User user, Target target,
            PermissionEditorRequestPayload request, String input) {
        if (!validKey(input)) return reply(request, Result.INVALID);
        var contexts = api.getContextManager();
        var options = contexts.getQueryOptions(user).orElseGet(contexts::getStaticQueryOptions);
        var result = user.getCachedData().getPermissionData(options).queryPermission(input.toLowerCase(Locale.ROOT));
        Result status = switch (result.result()) {
            case TRUE -> Result.ALLOWED;
            case FALSE -> Result.BLOCKED;
            case UNDEFINED -> Result.UNSET;
        };
        return new PermissionEditorStatePayload(request.requestId(), status, Optional.of(target), 0, 0,
                result.node() == null ? List.of() : List.of(entry(result.node())));
    }

    private static CompletableFuture<PermissionEditorStatePayload> mutate(LuckPerms api, User user, ServerPlayer actor,
            PermissionEditorRequestPayload request, String input) {
        NodeMap data = user.data();
        Node previous = null;
        Node replacement = null;
        if (request.action() == Action.ADD) {
            if (!validKey(input) || request.expiry() == Expiry.KEEP) return done(request, Result.INVALID);
            String key = input.toLowerCase(Locale.ROOT);
            NodeBuilder<?, ?> builder = Node.builder(key);
            replacement = withExpiry(builder.value(request.allowed()), request.expiry()).build();
            if (!NodeType.PERMISSION.matches(replacement)) return done(request, Result.INVALID);
            if (data.toCollection().stream().filter(LuckPermsPermissionEditor::directPermission)
                    .anyMatch(node -> node.getKey().equalsIgnoreCase(key) && node.getContexts().isEmpty())) {
                return done(request, Result.EXISTS);
            }
        } else {
            UUID id = request.entry().orElse(null);
            previous = data.toCollection().stream().filter(LuckPermsPermissionEditor::directPermission)
                    .filter(node -> nodeId(node).equals(id)).findFirst().orElse(null);
            if (previous == null) return done(request, Result.STALE);
            if (request.action() == Action.EDIT) {
                replacement = withExpiry(previous.toBuilder().value(request.allowed()), request.expiry()).build();
                if (replacement.equals(previous)) return done(request, Result.SAVED);
                if (data.toCollection().contains(replacement)) return done(request, Result.EXISTS);
            }
        }
        return save(api, user, actor, request, previous, replacement);
    }

    private static CompletableFuture<PermissionEditorStatePayload> save(LuckPerms api, User user, ServerPlayer actor,
            PermissionEditorRequestPayload request, Node previous, Node replacement) {
        NodeMap data = user.data();
        if (previous != null && !data.remove(previous).wasSuccessful()) return done(request, Result.STALE);
        if (replacement != null && !data.add(replacement).wasSuccessful()) {
            if (previous != null && !previous.hasExpired()) data.add(previous);
            return done(request, Result.EXISTS);
        }

        CompletableFuture<Void> saving;
        try {
            saving = api.getUserManager().saveUser(user);
        } catch (RuntimeException error) {
            saving = CompletableFuture.failedFuture(error);
        }

        return saving.handleAsync((unused, error) -> {
            if (error != null) {
                if (replacement != null) data.remove(replacement);
                if (previous != null && !previous.hasExpired()) data.add(previous);
                throw new CompletionException(error);
            }
            Node changed = replacement == null ? previous : replacement;
            LOG.info("玩家 {} ({}) 对 {} 执行 {}，节点 {}，值 {}，到期 {}，上下文 {}",
                    actor.getGameProfile().name(), actor.getUUID(), user.getUniqueId(), request.action(),
                    changed.getKey(), changed.getValue(), changed.getExpiry(), changed.getContexts());
            try {
                user.getCachedData().invalidate();
                var server = actor.level().getServer();
                ServerPlayer online = server.getPlayerList().getPlayer(user.getUniqueId());
                if (online != null) server.getCommands().sendCommands(online);
            } catch (RuntimeException failure) {
                LOG.warn("权限已保存，刷新在线玩家命令失败: {}", failure.getMessage());
            }
            try {
                api.getMessagingService().ifPresent(messaging -> messaging.pushUserUpdate(user));
            } catch (RuntimeException failure) {
                LOG.warn("权限已保存，向其他服务器同步失败: {}", failure.getMessage());
            }
            return reply(request, replacement == null ? Result.REMOVED : Result.SAVED);
        }, actor.level().getServer());
    }

    private static NodeBuilder<?, ?> withExpiry(NodeBuilder<?, ?> builder, Expiry expiry) {
        return switch (expiry) {
            case KEEP -> builder;
            case PERMANENT -> builder.clearExpiry();
            default -> builder.expiry(Instant.now().plusSeconds(expiry.seconds()));
        };
    }

    private static boolean validKey(String key) {
        return key.matches("[A-Za-z0-9_./:*\\-]+");
    }

    private static boolean directPermission(Node node) {
        return !node.hasExpired() && (NodeType.PERMISSION.matches(node) || NodeType.REGEX_PERMISSION.matches(node));
    }

    private static List<Context> contexts(Node node) {
        return node.getContexts().toSet().stream()
                .sorted(Comparator.comparing(Context::getKey)
                        .thenComparing(Context::getValue)).toList();
    }

    private static Entry entry(Node node) {
        String scope = contexts(node).stream().map(ctx -> ctx.getKey() + "=" + ctx.getValue())
                .collect(Collectors.joining(", "));
        return new Entry(nodeId(node), shorten(node.getKey(), 512), node.getValue(), expiry(node), shorten(scope, 512));
    }

    private static long expiry(Node node) {
        return node.hasExpiry() ? node.getExpiry().getEpochSecond() : 0;
    }

    private static UUID nodeId(Node node) {
        StringBuilder id = new StringBuilder();
        part(id, node.getType().name());
        part(id, node.getKey());
        id.append(node.getValue()).append(':').append(node.getExpiry()).append(':');
        for (var context : contexts(node)) {
            part(id, context.getKey());
            part(id, context.getValue());
        }
        return UUID.nameUUIDFromBytes(id.toString().getBytes(StandardCharsets.UTF_8));
    }

    private static void part(StringBuilder key, String part) {
        key.append(part.length()).append(':').append(part);
    }

    private static String shorten(String value, int max) {
        if (value.length() <= max) return value;
        int end = Character.isHighSurrogate(value.charAt(max - 2)) ? max - 2 : max - 1;
        return value.substring(0, end) + "…";
    }

    private static PermissionEditorStatePayload reply(PermissionEditorRequestPayload request, Result result) {
        return PermissionEditorStatePayload.of(request.requestId(), result);
    }

    private static CompletableFuture<PermissionEditorStatePayload> done(PermissionEditorRequestPayload request, Result result) {
        return CompletableFuture.completedFuture(reply(request, result));
    }
}
