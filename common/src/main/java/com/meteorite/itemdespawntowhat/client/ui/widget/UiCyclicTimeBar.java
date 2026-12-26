package com.meteorite.itemdespawntowhat.client.ui.widget;

import com.meteorite.meteosuikit.api.input.UiPointer;
import com.meteorite.meteosuikit.api.number.UiCyclicRangeValue;
import com.meteorite.meteosuikit.api.number.UiValueInteraction;
import com.meteorite.meteosuikit.api.input.UiInputContext;
import com.meteorite.meteosuikit.api.text.TextScroll;
import com.meteorite.meteosuikit.api.number.UiCyclicRange;
import com.meteorite.meteosuikit.api.number.UiRangeEnd;
import com.meteorite.meteosuikit.api.style.UiSliderPainter;
import com.meteorite.meteosuikit.api.style.UiSliderRole;
import com.meteorite.meteosuikit.api.style.UiSliderSkin;
import com.meteorite.meteosuikit.api.input.UiInteractionSession;
import com.meteorite.meteosuikit.api.number.UiNumbers;
import com.meteorite.meteosuikit.api.geometry.UiRect;
import com.meteorite.itemdespawntowhat.client.ui.theme.UiHostTheme;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * 昼夜时间条（宿主侧控件，底层用 kit 的周期区间核心）。
 * <p>交互语义委托 kit 的 {@link UiCyclicRange}：端点允许完整合法刻域、from&gt;to 表示跨零点、
 * 同刻为单点；普通拖动按 {@link #DRAG_STEP} 刻吸附，精确输入接受任意合法刻。
 * <p>0 刻对应 Minecraft 06:00 的换算由宿主的 formatter 提供，本类不假设世界时间。
 * <p>预设（全天/白天/夜间）由宿主注入，点击即一次提交。
 */
public final class UiCyclicTimeBar extends AbstractBarShell<UiCyclicRange> {

    /**
     * 区间提交回调：拖动释放、方向键抬起、精确输入提交与预设点击时回调一次最终刻域，预览过程不回调。
     */
    public interface Listener {

        void onCommitted(double fromTick, double toTick);
    }

    /**
     * 时间条提示文案：单点区间、跨零点与精确输入提示，由宿主提供本地化文本。
     */
    public record Texts(Component singlePoint, Component wrapHint, Component preciseHint) {
    }

    /**
     * 宿主注入的预设区间：点击即按该区间提交一次，不经过拖动预览。
     */
    public record Preset(Component label, double fromTick, double toTick) {
    }

    // 一天的刻数
    public static final double PERIOD = 24000.0D;
    // 普通拖动吸附刻
    public static final double DRAG_STEP = 100.0D;
    // 精确输入允许的刻域
    public static final double MIN_TICK = 0.0D;
    public static final double MAX_TICK = 23999.0D;

    private static final int PRESET_HEIGHT = 12;
    private static final int TRACK_COLOR_HEIGHT = 4;
    private static final int TICK_LABEL_MIN_GAP = 16;

    private final Texts texts;
    private final ValueTextBinding<Double, String> preciseBinding;
    private final List<Preset> presets = new ArrayList<>();

    private final @Nullable Listener listener;
    private UiRect presetRow = new UiRect(0, 0, 0, 0);
    private UiSliderSkin skin;
    private long themeRevision = -1;

    /**
     * 装配世界时间条与精确文本绑定；世界时间刻域和主题由宿主定义。
     *
     * @param theme    宿主主题
     * @param font     文本测量与绘制字体
     * @param texts    本地化提示
     * @param listener 可选的宿主提交监听器
     */
    public UiCyclicTimeBar(UiHostTheme theme, Font font, Texts texts, @Nullable Listener listener) {
        super(theme, font, Objects.requireNonNull(texts, "texts").preciseHint(), 16, new UiCyclicRange(PERIOD));
        this.texts = texts;
        this.listener = listener;
        this.core.setTickStep(DRAG_STEP);
        refreshTheme();
        this.core.setListener(new UiValueInteraction.Listener<>() {
            @Override
            public void committed(UiCyclicRangeValue startValue, UiCyclicRangeValue currentValue) {
                fireCommitted(currentValue.from(), currentValue.to());
            }

            @Override
            public void cancelled(UiCyclicRangeValue startValue, UiCyclicRangeValue restoredValue) {
                closePrecise();
            }
        });
        this.preciseBinding = new ValueTextBinding<>(core::selectedTick,
                core::setSelectedTick, precise::value, precise::setValue, UiCyclicTimeBar::parsePrecise,
                value -> Integer.toString((int) Math.round(value)), () -> {
        });
    }

    // 回填区间：不吸附、不回调、不产生历史
    public UiCyclicTimeBar setRange(double fromTick, double toTick) {
        this.core.setRange(fromTick, toTick);
        return this;
    }

    public UiCyclicTimeBar setPresets(List<Preset> next) {
        presets.clear();
        if (next != null) {
            presets.addAll(next);
        }
        return this;
    }

    public UiCyclicTimeBar setTicks(List<UiCyclicRange.Tick> ticks) {
        this.core.setTicks(ticks == null ? List.of() : ticks);
        return this;
    }

    // 刻度文字（0 刻 = 06:00 的换算由宿主提供）
    public UiCyclicTimeBar setFormatter(@Nullable Function<Double, Component> formatter) {
        this.core.setFormatter(formatter);
        return this;
    }

    public UiCyclicTimeBar setLabel(@Nullable Component label) {
        this.core.setLabel(label);
        return this;
    }

    public UiCyclicTimeBar setEnabled(boolean enabled) {
        applyEnabled(enabled);
        return this;
    }

    public UiCyclicTimeBar setVisible(boolean visible) {
        applyVisible(visible);
        return this;
    }

    @Override
    public void setBounds(int x, int y, int width, int height) {
        refreshTheme();
        int rowHeight = layoutRows(x, y, width, height);
        this.presetRow = new UiRect(x, trackRow.bottom(), bounds.width(),
                Math.clamp(bounds.bottom() - trackRow.bottom(), 0, PRESET_HEIGHT));
        // 高度预算够时提示独占一行；不够时留空，提示改在标签行内绘制
        layoutHintRow(LABEL_HEIGHT + rowHeight + presetRow.height());
        layoutCoreBounds();
        layoutPreciseRow(presetRow.bottom());
    }

    /**
     * 时间条不含提示行时所需的最小高度：标签行 + 轨道行 + 预设行。
     * <p>宿主按本值分配高度即可让绘制完全落在自身 bounds 内，聚焦提示会并入标签行的空白处显示。</p>
     *
     * @return 标签行、轨道行与预设行的高度之和
     */
    public static int baseHeight() {
        return LABEL_HEIGHT + TRACK_ROW_HEIGHT + PRESET_HEIGHT;
    }

    /**
     * 时间条带独立提示行时的首选高度：{@link #baseHeight()} 再加一行提示。
     * <p>宿主给足本高度时聚焦提示独占一行；否则提示并入标签行，不会压住预设按钮。</p>
     *
     * @return 标签行、轨道行、预设行与提示行的高度之和
     */
    public static int preferredHeight() {
        return baseHeight() + HINT_HEIGHT;
    }

    // ---- 渲染 ----

    /** {@inheritDoc} */
    @Override
    public void render(GuiGraphics graphics, Font renderFont, UiPointer incomingPointer) {
        refreshTheme();
        UiPointer pointer = incomingPointer.resolve(this).forTarget(this);
        if (!isVisible()) {
            return;
        }
        // 没有独立提示行时，聚焦提示挤进标签行的空白处，避免压住预设按钮
        drawLabelRow(graphics, hintRow == null && isFocused() && !preciseActive);
        drawTrack(graphics, pointer);
        drawPresets(graphics, pointer);
        if (preciseActive) {
            precise.render(graphics, renderFont, pointer);
        } else {
            drawHintRow(graphics, texts.preciseHint());
        }
    }

    private void drawLabelRow(GuiGraphics graphics, boolean inlineHint) {
        Component label = core.label();
        String left = label == null ? "" : label.getString();
        String trimmed = TextScroll.trimToWidth(font, left, Math.max(1, bounds.width() / 2));
        graphics.drawString(font, trimmed, bounds.x(), bounds.y(),
                isEnabled() ? theme.palette().surfaces().secondaryText() : theme.palette().surfaces().disabledText(), theme.textShadow());
        String range = tickText(core.from()) + " -> " + tickText(core.to());
        String state = core.isSinglePoint() ? texts.singlePoint().getString()
                : (core.crossesPeriod() ? texts.wrapHint().getString() : "");
        String right = TextScroll.trimToWidth(font, range + (state.isEmpty() ? "" : " " + state),
                Math.max(1, bounds.width() - font.width(trimmed) - HINT_GAP));
        int rightX = Math.max(bounds.x(), bounds.right() - font.width(right));
        if (inlineHint) {
            drawInlineHint(graphics, bounds.x() + font.width(trimmed), rightX, texts.preciseHint());
        }
        graphics.drawString(font, right, rightX, bounds.y(),
                isEnabled() ? theme.palette().surfaces().text() : theme.palette().surfaces().disabledText(), theme.textShadow());
    }

    private void refreshTheme() {
        if (themeRevision == theme.revision()) return;
        skin = theme.sliderSkin(UiSliderRole.COMPACT);
        core.setThumbWidth(skin.style().thumbWidth());
        themeRevision = theme.revision();
    }

    private void drawTrack(GuiGraphics graphics, UiPointer pointer) {
        if (trackRow.width() <= 0) {
            return;
        }
        int trackY = trackRow.y() + Math.max(0, (trackRow.height() - TRACK_COLOR_HEIGHT) / 2);
        int left = core.trackLeft();
        int right = core.trackRight();
        graphics.fill(left, trackY, right, trackY + TRACK_COLOR_HEIGHT,
                isEnabled() ? theme.palette().controls().scrollTrack() : theme.palette().controls().controlDisabled());
        int fromX = core.xOf(core.from());
        int toX = core.xOf(core.to());
        int highlight = isEnabled() ? theme.palette().controls().accent() : theme.palette().controls().controlDisabled();
        if (core.isSinglePoint()) {
            graphics.fill(Math.max(left, fromX - 1), trackY - 1, Math.min(right, fromX + 1),
                    trackY + TRACK_COLOR_HEIGHT + 1, highlight);
        } else if (core.crossesPeriod()) {
            // 跨零点：两段高亮，文字同时给出跨周期提示
            graphics.fill(fromX, trackY, right, trackY + TRACK_COLOR_HEIGHT, highlight);
            graphics.fill(left, trackY, toX, trackY + TRACK_COLOR_HEIGHT, highlight);
        } else {
            graphics.fill(fromX, trackY, toX, trackY + TRACK_COLOR_HEIGHT, highlight);
        }
        // 刻度线（有标签的刻度在间距足够时绘文字）
        List<UiCyclicRange.Tick> ticks = core.ticks();
        int gap = ticks.isEmpty() ? Integer.MAX_VALUE : Math.max(1, core.trackWidth() / ticks.size());
        for (UiCyclicRange.Tick tick : ticks) {
            int x = core.xOf(tick.tick());
            graphics.fill(x, trackRow.y(), x + 1, trackRow.y() + 2, theme.palette().surfaces().disabledText());
            if (tick.label() != null && gap >= TICK_LABEL_MIN_GAP) {
                String text = tick.label().getString();
                graphics.drawString(font, text, x - font.width(text) / 2, trackRow.y(), theme.palette().surfaces().disabledText(), theme.textShadow());
            }
        }
        UiRect track = new UiRect(left, trackY, Math.max(0, right - left), TRACK_COLOR_HEIGHT);
        UiRect filled = new UiRect(Math.min(fromX, toX), trackY, Math.abs(toX - fromX), TRACK_COLOR_HEIGHT);
        drawThumb(graphics, core.selectedEnd().other(), track, filled, pointer);
        drawThumb(graphics, core.selectedEnd(), track, filled, pointer);
        // 起点与终点用上下标线区分，保留主题手柄的完整画法；重合时仍能看到两种标线。
        drawEndMarker(graphics, fromX, trackRow.y(), theme.palette().controls().accent());
        drawEndMarker(graphics, toX, trackRow.bottom() - 1, theme.palette().controls().accentHover());
    }

    private void drawThumb(GuiGraphics graphics, UiRangeEnd end, UiRect track, UiRect filled, UiPointer pointer) {
        int x = core.xOf(end == UiRangeEnd.LOW ? core.from() : core.to());
        UiRect thumb = new UiRect(x - core.thumbWidth() / 2, trackRow.y(), core.thumbWidth(), trackRow.height());
        boolean selected = core.selectedEnd() == end;
        if (core.crossesPeriod()) {
            filled = end == UiRangeEnd.LOW
                    ? new UiRect(x, track.y(), track.right() - x, track.height())
                    : new UiRect(track.x(), track.y(), x - track.x(), track.height());
        }
        skin.painter().paintThumb(graphics, new UiSliderPainter.Frame(bounds, track, filled, thumb,
                new UiRect(0, 0, 0, 0), skin.style(), isEnabled(), isEnabled() && pointer.contains(thumb),
                selected && core.isDragging(), selected && isFocusVisible(), selected && core.isDragging(),
                false, false, false));
    }

    private void drawEndMarker(GuiGraphics graphics, int x, int y, int color) {
        if (trackRow.height() <= 0) return;
        int width = core.thumbWidth();
        graphics.fill(x - width / 2, y, x - width / 2 + width, y + 1,
                isEnabled() ? color : theme.palette().controls().controlDisabled());
    }

    private void drawPresets(GuiGraphics graphics, UiPointer pointer) {
        if (presets.isEmpty() || presetRow.height() <= 0) {
            return;
        }
        int x = presetRow.x();
        for (Preset preset : presets) {
            int width = Math.min(presetRow.width(), font.width(preset.label()) + 8);
            if (x + width > presetRow.right()) {
                break;
            }
            UiRect rect = new UiRect(x, presetRow.y(), width, presetRow.height());
            boolean activePreset = Math.abs(preset.fromTick() - core.from()) < 0.5D
                    && Math.abs(preset.toTick() - core.to()) < 0.5D;
            boolean hovered = isEnabled() && pointer.contains(rect);
            int fill = activePreset ? theme.palette().controls().controlSelected()
                    : (hovered ? theme.palette().controls().controlHover() : theme.palette().controls().controlFill());
            graphics.fill(rect.x(), rect.y(), rect.right(), rect.bottom(), fill);
            theme.drawBevel(graphics, rect, theme.palette().controls().controlBevelLight(), theme.palette().controls().controlBevelDark());
            String text = TextScroll.trimToWidth(font, preset.label().getString(), Math.max(1, width - 4));
            graphics.drawString(font, text, rect.x() + Math.max(0, (width - font.width(text)) / 2),
                    rect.y() + Math.max(0, (rect.height() - 8) / 2),
                    isEnabled() ? theme.palette().surfaces().text() : theme.palette().surfaces().disabledText(), theme.textShadow());
            x += width + 2;
        }
    }

    private String tickText(double tick) {
        if (core.formatter() != null) {
            return core.formatter().apply(tick).getString();
        }
        return Integer.toString((int) Math.round(tick));
    }

    // ---- 输入 ----

    // 时间条只响应左键
    @Override
    protected boolean acceptsClick(int button) {
        return button == GLFW.GLFW_MOUSE_BUTTON_LEFT;
    }

    // 预设按钮在边界判定之前命中，一次点击即一次提交
    @Override
    protected boolean handleShellClick(UiInputContext context) {
        double mouseX = context.pointerX();
        double mouseY = context.pointerY();
        Preset preset = presetAt(mouseX, mouseY);
        if (preset == null) {
            return false;
        }
        closePrecise();
        core.setRange(preset.fromTick(), preset.toTick());
        fireCommitted(preset.fromTick(), preset.toTick());
        return true;
    }

    private @Nullable Preset presetAt(double mouseX, double mouseY) {
        if (!presetRow.contains(mouseX, mouseY)) {
            return null;
        }
        int x = presetRow.x();
        for (Preset preset : presets) {
            int width = Math.min(presetRow.width(), font.width(preset.label()) + 8);
            if (x + width > presetRow.right()) {
                return null;
            }
            if (mouseX >= x && mouseX < x + width) {
                return preset;
            }
            x += width + 2;
        }
        return null;
    }

    // 合法刻域属于宿主世界时间规则，kit 只负责绑定与周期交互。
    private static @Nullable Double parsePrecise(String text) {
        Integer parsed = UiNumbers.parseInt(text);
        return parsed != null && parsed >= MIN_TICK && parsed <= MAX_TICK ? parsed.doubleValue() : null;
    }

    private void fireCommitted(double from, double to) {
        Listener current = listener;
        if (current != null) {
            current.onCommitted(from, to);
        }
    }

    @Override
    public Component accessibleName() {
        return Component.empty().append(tickText(core.from()) + " -> " + tickText(core.to())
                + (core.crossesPeriod() ? " " + texts.wrapHint().getString() : ""));
    }

    @Override
    protected boolean isCoreDragging() {
        return core.isDragging();
    }

    @Override
    protected UiRangeEnd coreSelectedEnd() {
        return core.selectedEnd();
    }

    @Override
    protected void endCoreInteraction(UiInteractionSession.EndReason reason) {
        core.endInteraction(reason);
    }

    @Override
    protected ValueTextBinding<Double, String> preciseBinding() {
        return preciseBinding;
    }

    // 捕获结束只收尾 kit 核心；精确输入行由生命周期入口统一关闭，不在此重复处理
    public void interactionEnded(UiInteractionSession.EndReason reason) {
        core.interactionEnded(reason);
    }

    // ---- kit 核心适配 ----

}
