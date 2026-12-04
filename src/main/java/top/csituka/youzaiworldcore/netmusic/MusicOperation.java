package top.csituka.youzaiworldcore.netmusic;

import java.util.Locale;

/** 全服或房主可为听众配置的操作。 */
public enum MusicOperation {
    PLAY(false, true), PAUSE(false, true), NEXT(false, true), PROGRESS(false, true),
    ADD(true, false), REMOVE(true, false), LIST(true, true);

    public final boolean serverDefault;
    public final boolean roomDefault;
    public final String command = name().toLowerCase(Locale.ROOT);

    MusicOperation(boolean serverDefault, boolean roomDefault) {
        this.serverDefault = serverDefault;
        this.roomDefault = roomDefault;
    }
}
