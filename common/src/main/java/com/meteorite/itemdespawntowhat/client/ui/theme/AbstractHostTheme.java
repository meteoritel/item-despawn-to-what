package com.meteorite.itemdespawntowhat.client.ui.theme;

import com.meteorite.meteosuikit.api.render.UiIcon;
import com.meteorite.meteosuikit.api.geometry.UiRect;
import net.minecraft.client.gui.GuiGraphics;
import com.meteorite.meteosuikit.api.style.UiControlSkin;
import com.meteorite.meteosuikit.api.style.UiControlRole;
import com.meteorite.meteosuikit.api.style.UiControlPainter;
import java.util.EnumMap;
import com.meteorite.meteosuikit.api.style.UiTooltipSkin;
import com.meteorite.meteosuikit.api.style.UiSurfaceStyle;
import com.meteorite.meteosuikit.api.style.UiTextScheme;
import com.meteorite.meteosuikit.api.style.UiThemeMetrics;
import java.util.function.Supplier;

/** 像素与扁平 Adapter 共用度量、语义图标和稳定 skin 缓存。 */
abstract class AbstractHostTheme implements UiHostTheme {
    private final Supplier<UiHostTheme> supplier = () -> this;
    private final EnumMap<UiControlRole, UiControlSkin> skins = new EnumMap<>(UiControlRole.class);
    @Override public Supplier<UiHostTheme> themeSupplier() { return supplier; }
    @Override public UiControlSkin controlSkin(UiControlRole role) {
        return skins.computeIfAbsent(role, key -> new UiControlSkin(controlStyle(key), UiControlPainter.FILL,
                controlTextColor(key), palette().surfaces().disabledText()));
    }
    private static final UiThemeMetrics METRICS = new UiThemeMetrics(
            UiTheme.PADDING, UiTheme.ROW_HEIGHT, UiTheme.TEXT_OFFSET, UiTheme.HEADER_HEIGHT,
            UiTheme.BORDER, UiTheme.SELECT_MARKER_WIDTH);

    private UiTooltipSkin tooltipSkin;
    private UiTextScheme textScheme;

    @Override public UiTooltipSkin tooltipSkin() {
        if (tooltipSkin == null) tooltipSkin = UiTooltipSkin.flat(surfaces());
        return tooltipSkin;
    }

    /** 浅灰表面与浅底浮层共用高对比度深色语义字色。 */
    @Override public UiTextScheme textScheme() {
        if (textScheme == null) {
            UiHostPalette p = palette();
            textScheme = new UiTextScheme(
                    p.description().tooltipTitle(),
                    p.surfaces().text(),
                    p.surfaces().secondaryText(),
                    p.surfaces().secondaryText(),
                    0xFF2B6032,
                    p.controls().danger(),
                    p.controls().accentPressed());
        }
        return textScheme;
    }

    @Override
    public UiSurfaceStyle surfaces() { return palette().surfaces(); }

    @Override
    public final UiThemeMetrics metrics() {
        return METRICS;
    }

    @Override
    public UiIcon icon(UiHostIcon role, boolean disabled) {
        return UiFlatSkin.icon(role, disabled, false);
    }

    @Override
    public void drawSurface(GuiGraphics graphics, UiRect rect, int fill, int border) {
        UiFlatSkin.drawSurface(graphics, rect, fill, border);
    }
}
