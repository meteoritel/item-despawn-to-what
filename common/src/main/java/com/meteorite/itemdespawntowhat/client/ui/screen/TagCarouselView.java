package com.meteorite.itemdespawntowhat.client.ui.screen;

import org.jetbrains.annotations.Nullable;
import com.meteorite.meteosuikit.api.input.UiPointerHit;
import com.meteorite.meteosuikit.api.input.UiPointer;
import com.meteorite.meteosuikit.api.input.UiFocusState;
import com.meteorite.meteosuikit.api.input.UiInputContext;
import com.meteorite.itemdespawntowhat.client.edit.TypeLabels;
import com.meteorite.meteosuikit.api.text.TextScroll;
import com.meteorite.meteosuikit.api.render.UiFlatText;
import com.meteorite.meteosuikit.api.input.UiInteractionSession;
import com.meteorite.meteosuikit.api.input.UiFocusTarget;
import com.meteorite.meteosuikit.api.geometry.UiRect;
import com.meteorite.meteosuikit.api.render.UiRenderLayers;
import com.meteorite.itemdespawntowhat.client.ui.shared.TagPreviewIcons;
import com.meteorite.itemdespawntowhat.client.ui.theme.UiHostTheme;
import com.meteorite.itemdespawntowhat.client.ui.theme.UiHostThemes;
import com.meteorite.meteosuikit.api.control.UiListView;
import com.meteorite.meteosuikit.api.control.UiWidget;
import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * 标签展开容器：上方展示当前成员，默认自动轮播，下方滚动列出全部成员。
 * <p>点击条目立即选中并停止轮播；选中被清除（点击空白处）或列表失焦后才恢复自动轮播。
 */
public final class TagCarouselView implements UiWidget, UiFocusTarget {

    // 宿主默认主题：屏幕按主题取色与绘制原语
    private final UiHostTheme THEME;

    private static final String UI = TypeLabels.UI_PREFIX + "tag.";
    // 预览区高度：轮播图标与名称
    private static final int HEADER_HEIGHT = 76;
    // 成员列表起始偏移
    private static final int LIST_TOP = 78;
    // 轮播图标边长
    private static final int PREVIEW_SIZE = 56;
    // 行内名称起始偏移（图标 18 + 间距）
    private static final int ROW_LABEL_X = 23;
    private final TagPreviewIcons.Tag tag;
    private final UiListView<TagPreviewIcons.Member> list;
    private UiRect bounds = new UiRect(0, 0, 0, 0);

    /**
     * 标签成员预览和列表共享主题，字体由渲染入口提供。
     */
    public TagCarouselView(UiHostTheme theme, TagPreviewIcons.Tag tag) {
        this.THEME = UiHostThemes.require(theme);
        this.tag = tag;
        list = new UiListView<>(THEME.themeSupplier(), (g, f, member, index, row, selected, hovered, focused) -> {
            member.icon().render(g, row.x() + 2, row.y() + 2, THEME.themeSupplier());
            UiRenderLayers.draw(g, UiRenderLayers.FOREGROUND, () -> g.drawString(f,
                    TextScroll.trimToWidth(f, member.name().getString(), row.width() - ROW_LABEL_X - 2, TextScroll.DEFAULT_ELLIPSIS),
                    row.x() + ROW_LABEL_X, row.y() + 6, THEME.palette().surfaces().text(), THEME.textShadow()));
        });
        list.setItems(tag.members());
        list.setRowHeight(22);
        list.setEmptyMessage(Component.translatable(UI + "empty"));
        list.setOnSelectionChanged(index -> {
            if (index >= 0) tag.carousel().select(index, Util.getMillis());
            else tag.carousel().resume(Util.getMillis());
        });
        list.setOnFocusChanged(focused -> {
            if (!focused) clearSelection();
        });
    }

    @Override
    public UiRect bounds() {
        return bounds;
    }

    @Override
    public void setBounds(int x, int y, int width, int height) {
        bounds = new UiRect(x, y, Math.max(0, width), Math.max(0, height));
        list.setBounds(x, y + LIST_TOP, width, Math.max(0, height - LIST_TOP));
    }

    /** {@inheritDoc} */
    @Override
    public void render(GuiGraphics graphics, Font font, UiPointer incomingPointer) {
        UiPointer pointer = incomingPointer.resolve(this).forTarget(this);
        THEME.drawInset(graphics, new UiRect(bounds.x(), bounds.y(), bounds.width(), HEADER_HEIGHT));
        tag.carousel().render(graphics,
                new UiRect(bounds.x() + (bounds.width() - PREVIEW_SIZE) / 2, bounds.y() + 2, PREVIEW_SIZE, PREVIEW_SIZE),
                Util.getMillis());
        int index = tag.carousel().index(Util.getMillis());
        if (index >= 0) {
            Component name = tag.members().get(index).name();
            UiRenderLayers.draw(graphics, UiRenderLayers.FOREGROUND, () -> UiFlatText.drawCentered(graphics, font,
                    TextScroll.trimToWidth(font, name.getString(), bounds.width() - 8, TextScroll.DEFAULT_ELLIPSIS),
                    bounds.x() + bounds.width() / 2, bounds.y() + 60, THEME.palette().surfaces().text(), THEME.textShadow()));
        }
        list.render(graphics, font, pointer);
    }

    /**
     * 恢复自动轮播：弹窗关闭导致视图失去交互时调用，避免再次打开时预览停在固定成员。
     */
    public void resumePolling() {
        if (list.selectedIndex() >= 0) {
            list.setSelectedIndex(-1);
        }
        tag.carousel().resume(Util.getMillis());
    }

    // 清除选中：已有选中行时走选中变化回调恢复轮播，否则直接恢复轮播。
    private void clearSelection() {
        if (list.selectedIndex() >= 0) {
            list.setSelectedIndex(-1);
        } else {
            tag.carousel().resume(Util.getMillis());
        }
    }

    @Override
    public boolean mousePressed(UiInputContext context) {
        double x = context.pointerX();
        double y = context.pointerY();
        int button = context.button();
        if (button == 0 && bounds.contains(x, y) && !list.bounds().contains(x, y)) {
            // 点击预览区视为取消选中并恢复轮播
            clearSelection();
        }
        return list.mousePressed(context);
    }

    @Override
    public boolean mouseDragged(UiInputContext context, double dx, double dy) {
        return list.mouseDragged(context, dx, dy);
    }

    @Override
    public boolean mouseReleased(UiInputContext context) {
        return list.mouseReleased(context);
    }

    /** 推进成员列表阻尼滚动。 */
    @Override
    public void advanceFrame(long nowMillis) {
        list.advanceFrame(nowMillis);
    }

    /** 作用域退出时停稳列表滚动。 */
    @Override
    public void scopeExited(UiInteractionSession.EndReason reason) {
        list.scopeExited(reason);
    }

    @Override
    public boolean mouseScrolled(UiInputContext context, double sx, double sy) {
        return list.mouseScrolled(context, sx, sy);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        return list.keyPressed(keyCode, scanCode, modifiers);
    }

    public UiFocusState focusState() {
        return list.focusState();
    }

    @Override
    public boolean canFocus() {
        return list.canFocus();
    }

    @Override
    public void focusChanged(boolean focused) {
        list.focusChanged(focused);
    }

    @Override
    public boolean isFocused() {
        return list.isFocused();
    }

    @Override
    public boolean activate() {
        return list.activate();
    }

    @Override
    public Component accessibleName() {
        return tag.label();
    }
    /** 使用当前布局解析实际命中，保留容器归属与叶子身份。 */
    @Override
    public @Nullable UiPointerHit hitTest(double x, double y) {
        if (!isVisible()) return null;
        UiPointerHit hit = list.hitTest(x, y);
        return hit == null ? null : hit.within(this);
    }

}
