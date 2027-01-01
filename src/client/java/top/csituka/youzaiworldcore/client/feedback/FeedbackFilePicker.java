package top.csituka.youzaiworldcore.client.feedback;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.client.Minecraft;
import org.lwjgl.sdl.SDLDialog;
import org.lwjgl.sdl.SDL_DialogFileCallback;
import org.lwjgl.system.MemoryUtil;
import org.lwjgl.system.Pointer;

/** SDL 原生选择器。回调返回后路径指针失效，先复制再切回客户端线程。 */
final class FeedbackFilePicker {
    private static final SDL_DialogFileCallback CALLBACK = SDL_DialogFileCallback.create(FeedbackFilePicker::chosen);
    private static FeedbackScreen pending;

    private FeedbackFilePicker() {}

    static void choose(Minecraft client, FeedbackScreen screen) {
        if (pending != null) return;
        pending = screen;
        try {
            SDLDialog.SDL_ShowOpenFileDialog(CALLBACK, 0L, client.getWindow().handle(), null, (String) null, true);
        } catch (RuntimeException | LinkageError error) {
            pending = null;
            screen.pickerFailed();
        }
    }

    private static void chosen(long userdata, long list, int filter) {
        List<Path> paths = new ArrayList<>();
        try {
            if (list != 0) {
                for (int i = 0; i < 6; i++) {
                    long pointer = MemoryUtil.memGetAddress(list + (long) i * Pointer.POINTER_SIZE);
                    if (pointer == 0) break;
                    paths.add(Path.of(MemoryUtil.memUTF8(pointer)));
                }
            }
        } catch (RuntimeException error) {
            paths.clear();
            list = 0;
        }
        boolean failed = list == 0;
        Minecraft client = Minecraft.getInstance();
        client.execute(() -> {
            FeedbackScreen screen = pending;
            pending = null;
            if (screen == null || client.gui.screen() != screen) return;
            if (failed) screen.pickerFailed();
            else if (!paths.isEmpty()) screen.onFilesDrop(paths);
        });
    }
}
