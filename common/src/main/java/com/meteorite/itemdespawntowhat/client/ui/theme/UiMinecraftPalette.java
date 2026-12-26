package com.meteorite.itemdespawntowhat.client.ui.theme;

import com.meteorite.meteosuikit.api.style.UiSurfaceRole;
import com.meteorite.meteosuikit.api.style.UiSurfaceStyle;
import com.meteorite.meteosuikit.api.style.UiMinecraftTheme;

/** 原版外观的宿主业务色；通用表面和提示直接消费 kit 默认定义。 */
public final class UiMinecraftPalette {

    // 工具类，禁止实例化
    private UiMinecraftPalette() {
    }

    // ---- 控件状态 ----

    // 自绘控件（复选框、时间条、目录网格等）的常态底色
    public static final int CONTROL_FILL = 0xFF3A3A3A;
    // 悬停底色：半透明白，叠在任意暗底上都是一档轻微提亮
    public static final int CONTROL_HOVER = 0x18FFFFFF;
    // 选中底色：不透明深灰，保证白字与勾选标记都清晰
    public static final int CONTROL_SELECTED = 0xFF2B2B2B;
    // 禁用底色
    public static final int CONTROL_DISABLED = 0xFF242424;
    // 控件外凸高光边
    public static final int CONTROL_BEVEL_LIGHT = 0xFF4A4A4A;
    // 控件外凸阴影边
    public static final int CONTROL_BEVEL_DARK = 0xFF0E0E0E;
    // 主要操作与勾选标记
    public static final int ACCENT = 0xFF6FA05B;
    // 主要操作悬停
    public static final int ACCENT_HOVER = 0xFF84B86E;
    // 主要操作按下色；暗底上也当勾选标记用，因此取亮档
    public static final int ACCENT_PRESSED = 0xFF9CD484;
    // 危险色：暗底上当文字、亮色块当填充都成立，与 FILLED_TEXT 成对
    public static final int DANGER = 0xFFFF5555;
    // 目录网格使用低对比度的实心隔行底色
    public static final int LIST_ROW_ODD = 0xFF1B1B1B;
    // 行内链接文字
    public static final int LINK = 0xFF7EB8FF;

    // ---- 状态 ----

    // 警告：作填充时配 FILLED_TEXT 深色文字
    public static final int WARNING = 0xFFFFAA00;
    // 成功：作填充时配 FILLED_TEXT 深色文字
    public static final int SUCCESS = 0xFF55FF55;
    // 状态栏错误文字
    public static final int STATUS_DANGER = DANGER;
    // 状态栏警告文字
    public static final int STATUS_WARNING = WARNING;
    // 实心状态色块上的文字：三类色块都是亮色，文字因此取深色
    public static final int FILLED_TEXT = 0xFF161616;

    // ---- 外壳 ----

    // 功能栏 / 工具列的分组线
    public static final int CHROME_DIVIDER = 0xFF3A3A3A;
    // 外壳上的自绘控件底色
    public static final int PANEL_CONTROL_FILL = 0xFF303030;

    /**
     * 组装本方案的宿主调色板。
     *
     * <p>条件画布使用暗底和浅色运算符文字，代码视图共用 JSON 语法色。
     * 亮色状态底板与 {@link #FILLED_TEXT} 成对，危险色也用于暗底上的错误文字。</p>
     */
    static UiHostPalette hostPalette() {
        UiHostPalette.Code code = UiHostPalette.codeDefaults();
        UiSurfaceStyle colors = UiMinecraftTheme.INSTANCE.surfaces();
        return new UiHostPalette(colors,
                new UiHostPalette.Controls(colors.tooltipText(), CONTROL_FILL, CONTROL_HOVER, CONTROL_SELECTED,
                        CONTROL_DISABLED, CONTROL_BEVEL_LIGHT, CONTROL_BEVEL_DARK, ACCENT, ACCENT_HOVER,
                        ACCENT_PRESSED, DANGER, LIST_ROW_ODD, LINK,
                        UiMinecraftTheme.INSTANCE.surfaceSkin(UiSurfaceRole.SCROLL_TRACK).style().background(),
                        UiMinecraftTheme.INSTANCE.surfaceSkin(UiSurfaceRole.SCROLL_THUMB).style().background(),
                        CHROME_DIVIDER, PANEL_CONTROL_FILL, 0xFF151515, 0xFF121212),
                new UiHostPalette.Status(WARNING, SUCCESS, colors.text(), colors.secondaryText(), STATUS_DANGER,
                        STATUS_WARNING, colors.text(), colors.secondaryText(), colors.text(), FILLED_TEXT),
                code, canvas(colors),
                new UiHostPalette.Description(0xFFFFE08A, 0xFF9FD1FF, 0xFF8FE0D6,
                        0xFF9FD1FF, 0xFF9FE0B4, 0xFFC8A8F0));
    }

    private static UiHostPalette.Canvas canvas(UiSurfaceStyle colors) {
        return new UiHostPalette.Canvas(
                0xFF181818, colors.panelBorder(), 0xFF303030, colors.secondaryText(),
                0xFF808080, ACCENT_PRESSED, 0xFFFFCC44,
                new UiHostPalette.Cards(0xFF272727, CONTROL_FILL, colors.panelFill(), 0xFF303030,
                        0xFF333333, 0xFF364531, 0xFF555555, ACCENT_PRESSED,
                        colors.text(), colors.secondaryText(), DANGER),
                new UiHostPalette.Operator(0xFF202933, 0xFF293949, 0xFF9FD1FF),
                new UiHostPalette.Operator(0xFF202E23, 0xFF2B4031, 0xFF9FE0B4),
                new UiHostPalette.Operator(0xFF2B2431, 0xFF3D3047, 0xFFC8A8F0),
                new UiHostPalette.Interaction(colors.text(), ACCENT, ACCENT_HOVER, CONTROL_FILL,
                        0xFF808080, CONTROL_SELECTED, 0x406FA05B),
                new UiHostPalette.Picker(colors.panelFill(), colors.panelBorder(), CONTROL_FILL, colors.headerText(),
                        0xFF414141, colors.text(), colors.secondaryText(), colors.disabledText()));
    }
}
