package com.meteorite.itemdespawntowhat.client.ui.widget;

import com.meteorite.meteosuikit.api.control.UiButtonWidget;

import com.meteorite.meteosuikit.api.input.UiPointerHit;
import com.meteorite.meteosuikit.api.input.UiPointer;
import com.meteorite.meteosuikit.api.input.UiFocusState;
import com.meteorite.meteosuikit.api.input.UiInteractionSession;
import com.meteorite.meteosuikit.api.input.UiInputContext;
import com.meteorite.meteosuikit.api.input.UiAction;
import com.meteorite.meteosuikit.api.control.UiControl;
import com.meteorite.meteosuikit.api.control.UiStatefulWidget;
import com.meteorite.meteosuikit.api.render.UiIcon;
import com.meteorite.meteosuikit.api.layout.UiLayoutNode;
import com.meteorite.meteosuikit.api.geometry.UiRect;
import com.meteorite.meteosuikit.api.text.UiLabelPresentation;
import com.meteorite.itemdespawntowhat.client.ui.theme.UiHostTheme;
import com.meteorite.itemdespawntowhat.client.ui.theme.UiMarkIcons;
import com.meteorite.itemdespawntowhat.client.ui.theme.UiHostThemes;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/** 宿主动作与轮询箭头的装配入口，文字、图标、按压和焦点共用 kit 控件的几何。 */
public final class UiButton implements UiButtonWidget, UiStatefulWidget {

    // 被委托的 kit 控件
    private final UiLabelPresentation label = new UiLabelPresentation();
    private final UiControl control = new UiControl(label);

    /**
     * 焦点能力与激活动作独立声明。
     */
    public UiButton setFocusable(boolean value) {
        control.setFocusable(value);
        return this;
    }

    /**
     * 取消尚未激活的按压。
     */
    public void cancelPress() {
        control.endInteraction(UiInteractionSession.EndReason.CANCEL);
        control.setPressed(false);
    }

    // 变体
    private final UiButtonVariant variant;
    // 字体（重新配置文本时需要）
    private final Font font;
    // 当前图标，可为 null
    private UiIcon icon;
    // 提示行
    private final List<Component> tooltip = new ArrayList<>();
    // 点击动作，可为 null
    private UiAction action;
    private static final int ICON_GAP = 3;
    private static final int INLINE_PADDING = 4;

    // 注入的宿主主题
    private final UiHostTheme theme;

    /** 创建共享 kit 核心状态与标签呈现的宿主按钮。 */
    public UiButton(UiHostTheme theme, Font font, Component label, UiButtonVariant variant, UiAction action) {
        this.theme = UiHostThemes.require(theme);
        control.setTheme(this.theme.themeSupplier(), variant.role());
        control.setFocusable(true);
        this.font = font;
        this.label.setOverflow(UiLabelPresentation.Overflow.ELLIPSIS_SCROLL);
        this.label.setText(label);
        this.variant = variant;
        this.action = action;
        applyContent();
        control.setEnabled(variant.interactive());
    }

    // 内容写入 kit 控件：文本、颜色、图标、提示与动作
    private void applyContent() {
        control.configure(font, label.text(), icon, tooltip, action);
    }

    /** 设置文本；与当前标签结构相同的组件不触发重配，逐帧刷新因此不产生复制与重测量 */
    public UiButton setLabel(Component label) {
        Component next = Objects.requireNonNull(label, "label");
        if (next.equals(this.label.text())) {
            return this;
        }
        this.label.setText(next);
        applyContent();
        return this;
    }

    // 设置图标；与当前图标相同的引用不触发重配
    public UiButton setIcon(UiIcon icon) {
        if (Objects.equals(this.icon, icon)) {
            return this;
        }
        this.icon = icon;
        applyContent();
        return this;
    }

    /** 页内按钮使用当前主题的行内动作皮肤，保留主次与危险角色。 */
    public UiButton inline() {
        control.setTheme(theme::inlineButtons, variant.role());
        control.setContentPadding(INLINE_PADDING);
        return this;
    }

    /** 为占满按钮的预览图标调整两侧留白。 */
    public UiButton setContentPadding(int padding) {
        control.setContentPadding(padding);
        return this;
    }

    /** 轮询按钮在标签右侧保留方向提示，主题切换时重新解析箭头颜色。 */
    public UiButton withCycleArrow() {
        UiMarkIcons.Mark arrow = UiMarkIcons.Mark.NEXT;
        control.setTrailingIcon(new UiIcon.Rendered(arrow.width(), arrow.height(), (graphics, box) -> {
            int color = isEnabled() ? theme.secondaryTextColor() : theme.textColor(false);
            UiMarkIcons.icon(arrow, color).render(graphics, box.x(), box.y());
        }));
        return this;
    }

    /**
     * 轮询样式在标签右侧预留的箭头宽度（含与标签的间距）。
     *
     * <p>轮询按钮的文案是变动取值，调用方按「最长文案」预留按钮宽时要用同一个数，
     * 否则文案会在箭头出现后被裁成省略号。</p>
     *
     * @return 箭头宽度与图标间距之和
     */
    public static int cycleArrowWidth() {
        return UiMarkIcons.Mark.NEXT.width() + ICON_GAP;
    }

    // 设置点击动作；同一动作不触发重配
    public UiButton setAction(UiAction action) {
        if (this.action == action) {
            return this;
        }
        this.action = action;
        applyContent();
        return this;
    }

    // 设置提示行；内容未变时不重配控件
    public UiButton setTooltip(Component... lines) {
        List<Component> next = List.of(lines);
        if (tooltip.equals(next)) {
            return this;
        }
        tooltip.clear();
        tooltip.addAll(next);
        applyContent();
        return this;
    }

    /** 更新实际可用性，非交互变体始终保持禁用。 */
    @Override
    public UiButton setEnabled(boolean enabled) {
        control.setEnabled(enabled && variant.interactive());
        return this;
    }

    /** 更新可见性，隐藏时结束核心按压。 */
    public UiButton setVisible(boolean visible) {
        control.setVisible(visible);
        return this;
    }

    /** {@inheritDoc} */
    @Override
    public Component label() {
        return label.text();
    }

    public UiButtonVariant variant() {
        return variant;
    }

    public boolean isPressed() {
        return control.isPressed();
    }

    /** 标签和前后图标使用 kit 的实际内容宽度。 */
    @Override
    public int preferredWidth(int padding) {
        return control.preferredWidth(padding);
    }

    /** {@inheritDoc} */
    @Override
    public List<UiLayoutNode> layoutNodes() {
        if (!isVisible() || bounds().width() <= 0 || bounds().height() <= 0) {
            return List.of();
        }
        return control.layoutNodes();
    }

    /** {@inheritDoc} */
    @Override
    public UiRect bounds() {
        return control.bounds();
    }

    /** {@inheritDoc} */
    @Override
    public boolean isEnabled() {
        return control.isEnabled();
    }

    /** {@inheritDoc} */
    @Override
    public boolean isVisible() {
        return control.isVisible();
    }

    /** {@inheritDoc} */
    @Override
    public UiFocusState focusState() {
        return control.focusState();
    }

    /** {@inheritDoc} */
    @Override
    public boolean canFocus() {
        return control.canFocus();
    }

    /** {@inheritDoc} */
    @Override
    public long focusRevision() {
        return control.focusRevision();
    }

    /** {@inheritDoc} */
    @Override
    public void setLayoutKey(String key) {
        control.setLayoutKey(key);
    }

    /** {@inheritDoc} */
    @Override
    public void setBounds(int x, int y, int width, int height) {
        control.setBounds(x, y, width, height);
    }

    /** {@inheritDoc} */
    @Override
    public void render(GuiGraphics graphics, Font font, UiPointer incomingPointer) {
        UiPointer pointer = incomingPointer.resolve(this).forTarget(this);
        if (!isVisible()) {
            return;
        }
        control.render(graphics, font, pointer);
    }

    @Override
    public boolean mousePressed(UiInputContext context) { return isVisible() && control.mousePressed(context); }

    @Override
    public boolean mouseReleased(UiInputContext context) { return control.mouseReleased(context); }

    @Override
    public void focusChanged(boolean focused) {
        control.focusChanged(focused);
    }

    /** {@inheritDoc} */
    @Override
    public boolean activate() {
        if (!isVisible() || !control.isHittable()) {
            return false;
        }
        return control.activate();
    }

    @Override
    public Component accessibleName() {
        return control.accessibleName();
    }

    public UiButton setAccessibleName(Component name) {
        control.setAccessibleName(name);
        return this;
    }
    /** 使用当前布局解析实际命中，保留容器归属与叶子身份。 */
    @Override
    public @Nullable UiPointerHit hitTest(double x, double y) {
        if (!isVisible()) return null;
        UiPointerHit hit = control.hitTest(x, y);
        return hit == null ? null : hit.within(this);
    }

}
