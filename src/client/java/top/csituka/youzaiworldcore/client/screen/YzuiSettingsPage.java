package top.csituka.youzaiworldcore.client.screen;

import net.minecraft.client.gui.screens.Screen;

/** 使用设置页全屏遮罩的菜单子页。父页只用于判定动画方向，返回动作仍由原页面处理。 */
public interface YzuiSettingsPage {
    /** 打开此页的上一级页面，直接从游戏进入时可以为空。 */
    Screen settingsParent();
}
