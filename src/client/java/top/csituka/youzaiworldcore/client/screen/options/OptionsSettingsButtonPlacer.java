package top.csituka.youzaiworldcore.client.screen.options;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.layouts.LinearLayout;
import net.minecraft.client.gui.screens.options.OptionsScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundSource;
import top.csituka.youzaiworldcore.client.screen.YouzaiWorldCoreSettingsScreen;
import top.csituka.youzaiworldcore.util.DebugLogger;

/** 原版选项页的附加控件参与原生布局、键盘导航及旁白。 */
public final class OptionsSettingsButtonPlacer {
    private OptionsSettingsButtonPlacer() {}

    /** 在标题和原生视场角行之间插入等宽的模组设置入口。 */
    public static void addSettings(OptionsScreen screen, LinearLayout header) {
        header.spacing(4);
        header.addChild(Button.builder(Component.translatable("options.youzaiworldcore.settings"),
                _ -> Minecraft.getInstance().gui.setScreen(new YouzaiWorldCoreSettingsScreen(screen)))
                .width(308).build());
        DebugLogger.CLIENT.debug("OptionsSettingsButton", "已在原版选项标题下放置模组设置入口");
    }

    /** 与音乐和声音页共用同一对原版音量选项，默认宽 150，列间距 8。 */
    public static void addVolume(LinearLayout header) {
        var options = Minecraft.getInstance().options;
        var volume = header.addChild(LinearLayout.horizontal().spacing(8));
        volume.addChild(options.getSoundSourceOptionInstance(SoundSource.MASTER).createButton(options));
        volume.addChild(options.getSoundSourceOptionInstance(SoundSource.MUSIC).createButton(options));
    }

    /** 按原版网格排版后的实际位置分配留白，兼容其他模组增减选项行。 */
    public static void align(LinearLayout header, int gridTop) {
        header.setY(Math.clamp((gridTop - header.getHeight()) / 2, 0, 11));
    }
}
