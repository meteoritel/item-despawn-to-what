package com.meteorite.itemdespawntowhat.client.ui.theme;

import com.meteorite.meteosuikit.api.geometry.UiRect;
import com.meteorite.meteosuikit.api.render.UiIcon;
import com.meteorite.meteosuikit.api.style.UiMinecraftTheme;
import com.meteorite.meteosuikit.api.style.UiStyleSource;
import com.meteorite.meteosuikit.api.style.UiStyles;
import com.meteorite.meteosuikit.api.style.UiSurfaceStyle;
import com.meteorite.meteosuikit.api.style.UiTextScheme;
import java.util.function.Supplier;
import net.minecraft.client.gui.GuiGraphics;

/** kit 完整原版外观的业务 Adapter；状态色、代码、画布和业务图标归宿主。 */
final class UiMinecraftHostTheme implements UiHostTheme, UiStyles.Forwarding {
    static final UiHostTheme INSTANCE = new UiMinecraftHostTheme();
    private final Supplier<UiHostTheme> supplier = () -> this;
    private final UiMinecraftTheme controls = UiMinecraftTheme.INSTANCE;
    private final EditorStyle editor = new EditorStyle(0, 0, 0, 0, false);
    private final UiHostPalette palette;
    private final UiTextScheme textScheme;

    private UiMinecraftHostTheme() {
        palette = UiMinecraftPalette.hostPalette();
        textScheme = new UiTextScheme(
                palette.description().tooltipTitle(),
                UiTextScheme.DARK.body(),
                UiTextScheme.DARK.label(),
                UiTextScheme.DARK.hint(),
                palette.status().success(),
                palette.controls().danger(),
                palette.controls().accentPressed());
    }

    @Override public EditorStyle editorStyle() { return editor; }
    @Override public UiStyleSource delegate() { return controls; }
    @Override public Supplier<UiHostTheme> themeSupplier() { return supplier; }
    @Override public UiHostPalette palette() { return palette; }
    @Override public UiSurfaceStyle surfaces() { return palette.surfaces(); }
    @Override public UiTextScheme textScheme() { return textScheme; }
    @Override public UiIcon icon(UiHostIcon role, boolean disabled) { return UiFlatSkin.icon(role, disabled, true); }

    /** 原版立体边：上/左高光、下/右阴影，颜色由调用方按业务语义给出。 */
    @Override
    public void drawBevel(GuiGraphics graphics, UiRect rect, int light, int dark) {
        if (rect.width() < 2 || rect.height() < 2) {
            return;
        }
        graphics.fill(rect.x(), rect.y(), rect.right() - 1, rect.y() + 1, light);
        graphics.fill(rect.x(), rect.y() + 1, rect.x() + 1, rect.bottom() - 1, light);
        graphics.fill(rect.x() + 1, rect.bottom() - 1, rect.right(), rect.bottom(), dark);
        graphics.fill(rect.right() - 1, rect.y() + 1, rect.right(), rect.bottom() - 1, dark);
    }

    /** 显式颜色的平面几何原语，供业务高亮与状态色块使用。 */
    @Override
    public void drawSurface(GuiGraphics graphics, UiRect rect, int fill, int border) {
        UiFlatSkin.drawSurface(graphics, rect, fill, border);
    }
}
