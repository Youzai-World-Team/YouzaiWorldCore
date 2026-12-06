package top.csituka.youzaiworldcore.client.accessor;

/** 读取当前可见分行及滚动状态，原始历史仍由 ChatComponent 保管。 */
public interface YzuiChatHistoryView {
    boolean youzaiworldcore$hasVisibleMessages();
    boolean youzaiworldcore$isAtBottom();
    java.util.List<net.minecraft.client.multiplayer.chat.GuiMessage.Line> youzaiworldcore$visibleLines();
}
