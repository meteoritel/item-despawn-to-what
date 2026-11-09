package com.meteorite.itemdespawntowhat.client.ui.shared;

import net.minecraft.client.Minecraft;
import com.meteorite.itemdespawntowhat.client.ui.kit.api.render.UiRenderLayers;
import net.minecraft.Util;
import net.minecraft.locale.Language;
import net.minecraft.world.level.block.Blocks;

/** 预览资源生命周期的宿主所有者；各类型缓存和目录名称索引平级消费同一世代。 */
public final class PreviewResources {
    private static Object world;
    private static Object language;
    private static Object models;
    private static Object epoch = new Object();
    private static long probedTick = Long.MIN_VALUE;
    private PreviewResources() {}

    /** 世界和语言当帧失效；模型身份探测在客户端游戏 tick 内合并。 */
    public static Object generation() {
        Object previousEpoch = epoch;
        Minecraft minecraft = Minecraft.getInstance();
        Object nextWorld = minecraft.level;
        Object nextLanguage = Language.getInstance();
        if (world != nextWorld || language != nextLanguage) {
            world = nextWorld;
            language = nextLanguage;
            models = null;
            probedTick = Long.MIN_VALUE;
            epoch = new Object();
        }
        long tick = Util.getMillis() / 50;
        if (tick != probedTick) {
            Object nextModels = minecraft.getBlockRenderer().getBlockModelShaper().getBlockModel(Blocks.STONE.defaultBlockState());
            probedTick = tick;
            if (models != nextModels) { models = nextModels; epoch = new Object(); }
        }
        if (epoch != previousEpoch) UiRenderLayers.releaseModels();
        return epoch;
    }

    /** 客户端 tick 观察世界与资源世代，及时释放旧实例和异步交接。 */
    public static void observe() { PreviewIcons.observeGeneration(generation()); }

    static boolean isCurrent(Object generation) {
        Minecraft minecraft = Minecraft.getInstance();
        return generation == epoch && world == minecraft.level && language == Language.getInstance()
                && models == minecraft.getBlockRenderer().getBlockModelShaper().getBlockModel(Blocks.STONE.defaultBlockState());
    }

    /** 界面关闭时短期保留近期就绪场景；世界和模型世代观察继续生效。 */
    public static void screenClosed() {
        PreviewIcons.retainRecent();
        CatalogPreviewIcons.clear();
    }

    /** 显式清理资源缓存；外部持有的 wrapper 下次绘制会按新世代取值。 */
    public static void release() {
        UiRenderLayers.releaseModels();
        PreviewIcons.clear();
        CatalogPreviewIcons.clear();
        world = null;
        language = null;
        models = null;
        probedTick = Long.MIN_VALUE;
        epoch = new Object();
    }
}
