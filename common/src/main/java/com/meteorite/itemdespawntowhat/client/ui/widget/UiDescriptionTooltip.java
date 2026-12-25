package com.meteorite.itemdespawntowhat.client.ui.widget;

import com.meteorite.itemdespawntowhat.client.edit.TypeLabels;
import com.meteorite.itemdespawntowhat.client.ui.shared.DescriptionLine;
import com.meteorite.itemdespawntowhat.client.ui.shared.DescriptionLine.Kind;
import com.meteorite.itemdespawntowhat.client.ui.shared.DescriptionLine.Tone;
import com.meteorite.itemdespawntowhat.client.ui.theme.UiHostPalette;
import com.meteorite.itemdespawntowhat.client.ui.theme.UiHostTheme;
import com.meteorite.itemdespawntowhat.client.ui.theme.UiTooltipIcons;
import com.meteorite.meteosuikit.api.geometry.UiRect;
import com.meteorite.meteosuikit.api.input.UiPointerHit;
import com.meteorite.meteosuikit.api.render.UiIcon;
import com.meteorite.meteosuikit.api.render.UiRichTooltip;
import com.meteorite.meteosuikit.api.render.UiRichTooltipSpec;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntFunction;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import org.jetbrains.annotations.Nullable;

/**
 * 条件节点、动作参数与规则摘要共用的悬停富提示适配器：将语义 {@link DescriptionLine} 列表
 * 组装为 kit 的 {@link UiRichTooltipSpec}，交由 {@link UiRichTooltip} 完成宽屏重排、高度截断与主题绘制。
 *
 * <p>相邻同缩进的 {@link Kind#ENTRY} 自动合并为流式胶囊条（{@code StatStrip}），压缩列表高度；
 * {@link Tone#DANGER} 行自动附带警告图标与左侧强调条，在浅灰像素底与原版暗底上均保持清晰层次。</p>
 */
public final class UiDescriptionTooltip {
    private static final int INDENT_PX = 8;
    private static final String DEFAULT_OVERFLOW_KEY = TypeLabels.UI_PREFIX + "tooltip.more_items";

    private final UiHostTheme theme;
    private final Font font;
    private @Nullable IntFunction<Component> overflowHint =
            omitted -> Component.translatable(DEFAULT_OVERFLOW_KEY, omitted);

    /**
     * 创建基于宿主主题的富提示适配器。
     *
     * @param theme 宿主主题，提供提示皮肤、文本语义色与调色板
     * @param font  绘制字体
     */
    public UiDescriptionTooltip(UiHostTheme theme, Font font) {
        this.theme = theme;
        this.font = font;
    }

    /** 覆盖溢出省略提示文案（用于按场景定制尾注，如引导进入触发页）。 */
    public void setOverflowHint(Component hint) {
        this.overflowHint = ignored -> hint;
    }

    /** 将语义行列表转换为不可变富提示规格。 */
    public UiRichTooltipSpec toSpec(List<DescriptionLine> lines) {
        UiRichTooltipSpec.Builder spec = UiRichTooltipSpec.builder();
        if (overflowHint != null) {
            spec.overflowHint(overflowHint);
        }
        int labelColor = theme.tooltipSkin().style().secondaryText();
        int index = 0;
        while (index < lines.size()) {
            DescriptionLine line = lines.get(index);
            switch (line.kind()) {
                case SPACER -> {
                    spec.blank();
                    index++;
                }
                case DIVIDER -> {
                    spec.divider();
                    index++;
                }
                case SECTION -> {
                    if (!line.text().getString().isBlank()) {
                        spec.sectionHeader(colored(line.text(), colorOf(line.tone())), null);
                    }
                    index++;
                }
                case ENTRY -> {
                    int indent = line.indent();
                    List<UiRichTooltipSpec.Chip> chips = new ArrayList<>();
                    while (index < lines.size()) {
                        DescriptionLine current = lines.get(index);
                        if (current.kind() != Kind.ENTRY || current.indent() != indent) {
                            break;
                        }
                        if (!current.text().getString().isBlank()) {
                            chips.add(new UiRichTooltipSpec.Chip(
                                    current.icon(), colored(current.text(), colorOf(current.tone())), true));
                        }
                        index++;
                    }
                    if (!chips.isEmpty()) {
                        spec.statStrip(chips, indent * INDENT_PX);
                    }
                }
                case FIELD -> {
                    if (!line.text().getString().isBlank()) {
                        MutableComponent composed = Component.empty();
                        if (line.label() != null && !line.label().getString().isBlank()) {
                            composed.append(colored(line.label(), labelColor)).append(Component.literal("  "));
                        }
                        composed.append(colored(line.text(), colorOf(line.tone())));
                        appendLine(spec, line.icon(), composed, line.indent() * INDENT_PX, line.tone() == Tone.DANGER);
                    }
                    index++;
                }
                case TEXT -> {
                    if (!line.text().getString().isBlank()) {
                        boolean danger = line.tone() == Tone.DANGER;
                        UiIcon icon = line.icon() != null ? line.icon()
                                : danger ? UiTooltipIcons.icon(UiTooltipIcons.Icon.WARNING) : null;
                        appendLine(spec, icon, colored(line.text(), colorOf(line.tone())),
                                line.indent() * INDENT_PX, danger);
                    }
                    index++;
                }
            }
        }
        return spec.build();
    }

    /** 构造可直接挂到 {@link UiPointerHit#withPresentation} 的富提示呈现回调。 */
    public UiPointerHit.Tooltip presentation(UiRect bounds, List<DescriptionLine> lines) {
        return UiRichTooltip.presentation(toSpec(lines), bounds, theme);
    }

    /** 在宿主可视区域内绘制结构化富提示。 */
    public void render(GuiGraphics graphics, UiRect bounds, List<DescriptionLine> lines, int mouseX, int mouseY) {
        UiRichTooltipSpec spec = toSpec(lines);
        if (spec.isEmpty()) {
            return;
        }
        UiRichTooltip.render(graphics, font, bounds, spec, mouseX, mouseY, theme);
    }

    private static void appendLine(UiRichTooltipSpec.Builder spec, @Nullable UiIcon icon,
                                   Component text, int indentPx, boolean accentBar) {
        if (icon != null) {
            spec.iconLine(icon, text, indentPx, accentBar);
        } else {
            spec.line(text, indentPx, accentBar);
        }
    }

    private static Component colored(Component text, int color) {
        return text.copy().withStyle(style -> style.withColor(color));
    }

    private int colorOf(Tone tone) {
        UiHostPalette palette = theme.palette();
        return switch (tone) {
            case TITLE, SECTION -> palette.description().tooltipTitle();
            case VALUE -> theme.tooltipSkin().style().tooltipText();
            case ALL -> palette.description().tooltipAll();
            case ANY -> palette.description().tooltipAny();
            case NOT -> palette.description().tooltipNot();
            case METRIC -> palette.description().tooltipMetric();
            case REFERENCE -> palette.description().tooltipReference();
            case NOTE -> theme.tooltipSkin().style().secondaryText();
            case DANGER -> palette.controls().danger();
        };
    }
}
