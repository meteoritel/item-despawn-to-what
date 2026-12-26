package com.meteorite.itemdespawntowhat.client.ui.theme;

import com.meteorite.meteosuikit.api.geometry.UiRect;
import com.meteorite.meteosuikit.api.render.UiIcon;
import com.meteorite.meteosuikit.api.style.UiStyleSource;
import com.meteorite.meteosuikit.api.style.UiSurfaceRole;
import java.util.function.Supplier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/**
 * 宿主主题的完整视觉入口：扩展 kit 的通用 skin 与度量，补充业务配色、语义表面和图标角色。
 * <p>主题 Adapter 提供不可变定义；屏幕通过稳定 Context 发布正文与画布组合，
 * 消费者只读取所属来源，无需管理资源图集或刷新次序。</p>
 */
public interface UiHostTheme extends UiStyleSource {

    /** 供 kit 控件与图标读取实时样式的稳定供应器；不可变主题直接返回自身，上下文实现读取当前已发布主题。 */
    default Supplier<UiHostTheme> themeSupplier() {
        return () -> this;
    }

    /** 按职责组合的不可变业务视觉值。 */
    UiHostPalette palette();

    /** 行内动作可以使用独立的按钮外形，角色与交互仍由 kit 解析。 */
    default UiStyleSource inlineButtons() { return this; }

    /** 编辑页的页签边距、卡片标题装饰与正文底板由同一主题提供。 */
    EditorStyle editorStyle();

    /** 编辑器的标题栏、页签与卡片外观，间距以逻辑像素度量。 */
    record EditorStyle(int tabInset, int contentGap, int titleStripeWidth, int contentFill, boolean framedHeader) {
        /** 画布可直接承托卡片时跳过正文填充。 */
        public void drawContent(GuiGraphics graphics, UiRect area) {
            if (contentFill != 0) {
                graphics.fill(area.x() - 2, area.y() - 2, area.right() + 2, area.bottom(), contentFill);
            }
        }
    }

    /** 带外框的页面为窗口描边留出位置，通栏标题直接使用皮肤自带的底部分隔线。 */
    default void drawEditorHeader(GuiGraphics graphics, int width, int height) {
        if (!editorStyle().framedHeader()) {
            drawHeader(graphics, new UiRect(0, 0, width, height));
            return;
        }
        int inset = border();
        drawHeader(graphics, new UiRect(inset, inset, Math.max(0, width - inset * 2), Math.max(0, height - inset)));
        drawDivider(graphics, 0, height, width);
    }

    /** 标题、图标与分隔线共享同一基线，左侧装饰按主题预留空间。 */
    default void drawCardHeader(GuiGraphics graphics, Font font, UiRect area, @Nullable UiIcon icon, Component title) {
        if (area.width() <= 0) {
            return;
        }
        int dividerY = area.bottom() - 5;
        int centerY = area.y() + (dividerY - area.y()) / 2;
        int textY = centerY - font.lineHeight / 2;
        int titleX = area.x();
        int stripe = editorStyle().titleStripeWidth();
        if (stripe > 0) {
            graphics.fill(titleX, textY, titleX + stripe, textY + font.lineHeight, palette().controls().accent());
            titleX += stripe + padding();
        }
        if (icon != null) {
            icon.render(graphics, titleX, centerY - icon.height() / 2, themeSupplier());
            titleX += icon.width() + padding();
        }
        var lines = font.split(title, Math.max(1, area.right() - titleX));
        if (!lines.isEmpty()) {
            graphics.drawString(font, lines.getFirst(), titleX, textY, surfaces().text(), textShadow());
        }
        drawSurface(graphics, new UiRect(area.x(), dividerY, area.width(), 2), UiSurfaceRole.DIVIDER);
    }

    // ---- 结构绘制 ----

    /** 仅绘制几何立体边；颜色由所属主题提供。 */
    void drawBevel(GuiGraphics graphics, UiRect rect, int light, int dark);

    // ---- 宿主业务视觉 ----

    /** 按业务用途解析图标；禁用状态与底色配套，调用方不接触图集行号。 */
    UiIcon icon(UiHostIcon role, boolean disabled);

    /** 显式颜色的平面几何原语，供业务高亮使用。 */
    void drawSurface(GuiGraphics graphics, UiRect rect, int fill, int border);
}
