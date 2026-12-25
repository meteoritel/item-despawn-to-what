package com.meteorite.itemdespawntowhat.client.ui.theme;

import com.meteorite.itemdespawntowhat.Constants;
import com.meteorite.meteosuikit.api.render.UiIcon;
import com.meteorite.meteosuikit.api.render.UiIconSheet;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import org.jetbrains.annotations.Nullable;

/**
 * 悬停富提示使用的 10×10 像素图标精灵图集。
 *
 * <p>图集位于 {@code textures/gui/editor/tooltip_icons.png}（8 列 × 2 行，每格 10×10 像素），
 * 每个字形自带深色轮廓与高对比度配色，在浅灰像素提示面板与原版暗底提示面板上均可清晰辨认。</p>
 */
public final class UiTooltipIcons {

    private static final ResourceLocation SHEET_TEXTURE = ResourceLocation.fromNamespaceAndPath(
            Constants.MOD_ID, "textures/gui/editor/tooltip_icons.png");
    private static final int CELL_SIZE = 10;
    private static final int COLUMNS = 8;
    private static final int ROWS = 2;

    private static final UiIconSheet SHEET = new UiIconSheet(SHEET_TEXTURE, CELL_SIZE, CELL_SIZE, COLUMNS, ROWS);
    private static final Map<Icon, UiIcon> ICONS = SHEET.registry(Icon.class, Icon::row, Icon::column);

    private UiTooltipIcons() {
    }

    /** 精灵图集中的全部提示图标，行列均从 0 起。 */
    public enum Icon {
        /** 维度条件（下界传送门框）。 */
        DIMENSION(0, 0),
        /** 生物群系条件（像素橡树）。 */
        BIOME(0, 1),
        /** 天气条件（云朵与雨滴）。 */
        WEATHER(0, 2),
        /** 露天条件（太阳）。 */
        OUTDOOR(0, 3),
        /** 周围方块条件（等轴草方块）。 */
        BLOCK(0, 4),
        /** 催化剂条件（琥珀晶石）。 */
        CATALYST(0, 5),
        /** 流体浸润条件（水滴）。 */
        FLUID(0, 6),
        /** 时间段条件（金表）。 */
        TIME(0, 7),
        /** 高度范围条件（纵向双向箭头）。 */
        HEIGHT(1, 0),
        /** 光照范围条件（火把）。 */
        LIGHT(1, 1),
        /** 逻辑「全部满足」徽标。 */
        LOGIC_ALL(1, 2),
        /** 逻辑「任一满足」徽标。 */
        LOGIC_ANY(1, 3),
        /** 逻辑「非」徽标。 */
        LOGIC_NOT(1, 4),
        /** 自定义或第三方条件/效果星标。 */
        CUSTOM(1, 5),
        /** 问题与不可用警示三角。 */
        WARNING(1, 6),
        /** 标签引用徽标。 */
        TAG(1, 7);

        private final int row;
        private final int column;

        Icon(int row, int column) {
            this.row = row;
            this.column = column;
        }

        int row() {
            return row;
        }

        int column() {
            return column;
        }
    }

    /** 按枚举键取得固定 10×10 精灵图标。 */
    public static UiIcon icon(Icon key) {
        return ICONS.get(key);
    }

    /** 按条件类型解析对应的提示图标；未内置的第三方或未知类型回落为 {@link Icon#CUSTOM}。 */
    public static UiIcon forConditionType(@Nullable ResourceLocation type) {
        if (type == null || !Constants.ID_NAMESPACE.equals(type.getNamespace())) {
            return icon(Icon.CUSTOM);
        }
        return switch (type.getPath()) {
            case "dimension" -> icon(Icon.DIMENSION);
            case "biome" -> icon(Icon.BIOME);
            case "weather" -> icon(Icon.WEATHER);
            case "outdoor" -> icon(Icon.OUTDOOR);
            case "surrounding_blocks" -> icon(Icon.BLOCK);
            case "catalyst_present" -> icon(Icon.CATALYST);
            case "fluid_present" -> icon(Icon.FLUID);
            case "time_of_day" -> icon(Icon.TIME);
            case "y_level" -> icon(Icon.HEIGHT);
            case "light_level" -> icon(Icon.LIGHT);
            default -> icon(Icon.CUSTOM);
        };
    }
}
