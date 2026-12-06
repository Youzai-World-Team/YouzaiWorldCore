package top.csituka.youzaiworldcore.client.accessor;

/** 仅读取聊天显示队列是否为空，不暴露或复制消息历史。 */
public interface YzuiChatHistoryView {
    boolean youzaiworldcore$hasVisibleMessages();
}
