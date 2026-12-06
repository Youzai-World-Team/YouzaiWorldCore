package top.csituka.youzaiworldcore.client.accessor;

/** 补全说明层的命中区域，用于阻止点击或滚轮穿透到下方聊天消息。 */
public interface YzuiSuggestionDescriptionBounds {
    boolean youzaiworldcore$containsDescription(double x, double y);
}
