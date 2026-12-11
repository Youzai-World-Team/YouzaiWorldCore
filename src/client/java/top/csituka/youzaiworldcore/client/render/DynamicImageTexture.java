package top.csituka.youzaiworldcore.client.render;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.GpuSampler;
import java.util.function.Supplier;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureProvider2d;
import net.minecraft.client.renderer.texture.TextureResources;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;

/** 动态图片的 26.4 纹理提供器；保存像素副本以支持资源重载，释放原生图片的所有权。 */
public class DynamicImageTexture extends TextureProvider2d implements AutoCloseable {
    private final Supplier<String> label;
    private final int width;
    private final int height;
    private byte[] pixels;
    private TextureResources resources;

    public DynamicImageTexture(Supplier<String> label, NativeImage image) {
        this.label = label;
        width = image.getWidth();
        height = image.getHeight();
        try (image) {
            pixels = new byte[Math.multiplyExact(Math.multiplyExact(width, height), 4)];
            image.getPixelBytes().get(pixels);
        }
    }

    public DynamicImageTexture(String label, int width, int height, boolean clear) {
        this(() -> label, new NativeImage(width, height, clear));
    }

    @Override
    public TextureContents prepareState(ResourceManager manager, Identifier id) {
        NativeImage image = new NativeImage(width, height, false);
        image.getPixelBytes().put(pixels);
        return new TextureContents(image, null);
    }

    @Override
    public TextureResources createTexture(TextureContents contents, Identifier id) {
        resources = TextureResources.from2dImage(label, contents.image(), getSampler());
        return resources;
    }

    public GpuSampler getSampler() {
        return RenderSystem.getSamplerCache().getClampToEdge(com.mojang.renderpearl.api.textures.FilterMode.NEAREST);
    }

    /** 更新地图像素；尚未首次绘制时由提供器直接读取最新副本。 */
    public void update(byte[] pixels) {
        if (pixels.length != width * height * 4) throw new IllegalArgumentException("纹理像素尺寸不匹配");
        this.pixels = pixels.clone();
        if (resources == null) return;
        try (NativeImage image = new NativeImage(width, height, false)) {
            image.getPixelBytes().put(pixels);
            var encoder = RenderSystem.getDevice().createCommandEncoder();
            encoder.writeToTexture(resources.texture(), image.getPixelBytes(), 0, 0, 0, 0, width, height);
            encoder.submit();
        }
    }

    @Override
    public void releaseTexture(TextureResources texture) {
        super.releaseTexture(texture);
        if (resources == texture) resources = null;
    }

    @Override
    public void close() {
        if (resources != null) releaseTexture(resources);
    }
}
