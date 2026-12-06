package top.csituka.youzaiworldcore.client.chat;

import com.mojang.brigadier.ParseResults;
import com.mojang.brigadier.suggestion.IntegerSuggestion;
import com.mojang.brigadier.suggestion.Suggestion;
import com.mojang.brigadier.tree.LiteralCommandNode;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;

import java.util.ArrayList;
import java.util.List;

/**
 * 按实际 Brigadier 节点查找用途说明，不解析或展示密码等参数值。
 * 原生 tooltip 优先；内置文案通过资源包语言键扩展，不改命令权限和执行树。
 */
public final class CommandBranchHelp {
    public static final String PREFIX = "command_help.youzaiworldcore.";

    private CommandBranchHelp() {
    }

    /** 只把已解析的字面量加入路径，避免同名分支或带空格参数匹配错误。 */
    public static <S> String path(ParseResults<S> parse, Suggestion suggestion) {
        if (parse == null)
            return "";
        int start = suggestion.getRange().getStart();
        var literals = new ArrayList<String>();
        var context = parse.getContext();
        while (context != null) {
            for (var parsed : context.getNodes()) {
                if (parsed.getRange().getEnd() <= start && parsed.getNode() instanceof LiteralCommandNode<?>)
                    literals.add(parsed.getNode().getName());
            }
            context = context.getChild();
        }
        var parent = parse.getContext().findSuggestionContext(start).parent;
        if (parent.getChild(suggestion.getText()) instanceof LiteralCommandNode<?>)
            literals.add(suggestion.getText());
        return String.join(".", literals);
    }

    /** 有参数或未提供细分说明时显示最近的父分支用途；未知命令明确显示缺少说明。 */
    public static Component description(String path) {
        if (path.startsWith("minecraft:"))
            path = path.substring("minecraft:".length());
        while (!path.isEmpty()) {
            String key = PREFIX + path;
            if (Language.getInstance().has(key))
                return Component.translatable(key);
            int split = path.lastIndexOf('.');
            path = split < 0 ? "" : path.substring(0, split);
        }
        return Component.translatable("chat.youzaiworldcore.no_description");
    }

    /** 保留服务器或第三方 tooltip，并保留整数补全的排序语义。 */
    @SuppressWarnings("null")
    public static <S> List<Suggestion> enrich(ParseResults<S> parse, List<Suggestion> suggestions) {
        return suggestions.stream().map(suggestion -> {
            if (suggestion.getTooltip() != null)
                return suggestion;
            Component help = description(path(parse, suggestion));
            return suggestion instanceof IntegerSuggestion number
                    ? new IntegerSuggestion(number.getRange(), number.getValue(), help)
                    : new Suggestion(suggestion.getRange(), suggestion.getText(), help);
        }).toList();
    }

    @SuppressWarnings("null")
    public static Component tooltip(Suggestion suggestion) {
        return suggestion.getTooltip() == null ? description("") : ComponentUtils.fromMessage(suggestion.getTooltip());
    }
}
