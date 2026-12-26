package com.meteorite.itemdespawntowhat.client.ui.widget;

import com.meteorite.meteosuikit.api.control.UiStatefulWidget;
import com.meteorite.meteosuikit.api.control.UiWidgetShell;
import com.meteorite.meteosuikit.api.input.UiFocusState;
import com.meteorite.meteosuikit.api.style.UiControlStyle;
import com.meteorite.meteosuikit.api.style.UiSurfaceRole;
import com.meteorite.meteosuikit.api.input.UiPointer;
import com.meteorite.meteosuikit.api.input.UiInputContext;
import com.meteorite.meteosuikit.api.text.TextScroll;
import com.meteorite.meteosuikit.api.layout.UiLayoutNode;
import com.meteorite.meteosuikit.api.layout.UiLayoutSource;
import com.meteorite.meteosuikit.api.geometry.UiRect;
import com.meteorite.itemdespawntowhat.client.ui.theme.UiHostTheme;
import com.meteorite.itemdespawntowhat.client.ui.theme.UiHostThemes;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/** 分段与页签共用等宽布局、键盘导航和选择模型，表面由各自的主题角色提供。 */
public final class UiSegmentedControl implements UiStatefulWidget, UiLayoutSource {
    private final UiSurfaceRole role;
    // 段内文字左右各保留的像素，避免文字贴边
    private static final int LABEL_INSET = 4;
    // 键盘焦点指示点边长（像素）
    private static final int FOCUS_DOT_SIZE = 3;
    // 键盘焦点指示点距段左边界的像素
    private static final int FOCUS_DOT_INSET = 4;

    /**
     * 单个分段选项：{@code value} 为回传宿主的选择值且必填，{@code label} 为段内文案，为空时用 {@code value} 兜底。
     */
    public record Option(String value, Component label) {
        public Option {
            Objects.requireNonNull(value, "value");
            if (label == null) {
                label = Component.literal(value);
            }
        }
    }

    private final Font font;
    private List<Option> options = List.of();
    private int navigationIndex = -1;
    private String selected = "";
    private final UiWidgetShell shell = new UiWidgetShell(this);
    private @Nullable Consumer<String> onChanged;

    // 注入的宿主主题
    private final UiHostTheme theme;

    /** {@inheritDoc} */
    @Override public UiRect bounds() { return shell.bounds(); }
    /** {@inheritDoc} */
    @Override public boolean isEnabled() { return shell.isEnabled(); }
    /** {@inheritDoc} */
    @Override public boolean isVisible() { return shell.isVisible(); }
    /** {@inheritDoc} */
    @Override public UiFocusState focusState() { return shell.focusState(); }
    /** {@inheritDoc} */
    @Override public void setLayoutKey(String key) { shell.setLayoutKey(key); }

    /** 用于表单内的互斥选项。 */
    public UiSegmentedControl(UiHostTheme theme, Font font, List<Option> options) {
        this(theme, font, options, UiSurfaceRole.SEGMENT);
    }

    /** 页签与编辑分区配对，使用独立的底边与选中图案。 */
    public static UiSegmentedControl tabs(UiHostTheme theme, Font font, List<Option> options) {
        return new UiSegmentedControl(theme, font, options, UiSurfaceRole.TAB);
    }

    private UiSegmentedControl(UiHostTheme theme, Font font, List<Option> options, UiSurfaceRole role) {
        this.role = role;
        this.theme = UiHostThemes.require(theme);
        this.font = Objects.requireNonNull(font, "font");
        setOptions(options);
    }

    // 设置候选项；若当前选中值不在候选中，则回退到第一项
    public UiSegmentedControl setOptions(List<Option> next) {
        List<Option> copy = new ArrayList<>();
        if (next != null) {
            for (Option option : next) {
                if (option != null) {
                    copy.add(option);
                }
            }
        }
        this.options = List.copyOf(copy);
        boolean present = false;
        for (Option option : this.options) {
            if (option.value().equals(selected)) {
                present = true;
                break;
            }
        }
        if (!present) {
            this.selected = this.options.isEmpty() ? "" : this.options.getFirst().value();
        }
        return this;
    }

    public List<Option> options() {
        return options;
    }

    public String selected() {
        return selected;
    }

    // 选中下标，无选中返回 -1
    public int selectedIndex() {
        for (int i = 0; i < options.size(); i++) {
            if (options.get(i).value().equals(selected)) {
                return i;
            }
        }
        return -1;
    }

    // 直接设置选中值（不回调），用于从草稿回填
    public UiSegmentedControl setSelected(@Nullable String value) {
        this.selected = "";
        if (value == null) {
            return this;
        }
        for (Option option : options) {
            if (option.value().equals(value)) {
                this.selected = value;
                return this;
            }
        }
        return this;
    }

    public UiSegmentedControl setOnChanged(@Nullable Consumer<String> listener) {
        this.onChanged = listener;
        return this;
    }

    /** 禁用时结束当前交互，复合控件同步子目标资格。 */
    public UiSegmentedControl setEnabled(boolean nextEnabled) {
        shell.setEnabled(nextEnabled);
        return this;
    }

    /** 隐藏时结束当前交互并退出焦点序列，恢复显示保留内容。 */
    public UiSegmentedControl setVisible(boolean nextVisible) {
        shell.setVisible(nextVisible);
        return this;
    }

    public int preferredWidth(int padding) {
        int total = 0;
        for (Option option : options) {
            total += font.width(option.label()) + padding * 2;
        }
        return total;
    }

    /** {@inheritDoc} */
    @Override
    public void setBounds(int x, int y, int width, int height) {
        shell.setBounds(x, y, width, height);
    }

    // 第 index 段的矩形：按控件宽度均分，各段宽度相差不超过 1 像素（整数像素无法整除时的最小偏差）
    private UiRect segmentRect(int index) {
        int count = options.size();
        if (count == 0) {
            return new UiRect(bounds().x(), bounds().y(), 0, 0);
        }
        int left = bounds().x() + (int) ((long) bounds().width() * index / count);
        int right = bounds().x() + (int) ((long) bounds().width() * (index + 1) / count);
        return new UiRect(left, bounds().y(), Math.max(0, right - left), bounds().height());
    }

    // 鼠标位置落在哪一段，未命中返回 -1
    private int indexAt(double mouseX, double mouseY) {
        if (options.isEmpty() || !bounds().contains(mouseX, mouseY)) {
            return -1;
        }
        for (int i = 0; i < options.size(); i++) {
            if (segmentRect(i).contains(mouseX, mouseY)) {
                return i;
            }
        }
        return -1;
    }

    /**
     * 导出分段控件的只读排版快照：每个候选项一个 CONTROL，矩形取该段均分后的真实命中区。
     *
     * <p>段矩形同时决定命中，快照里的中心点必然落在该段上，探针据此点击与真实输入走同一条路径；
     * 带宽按段宽扣掉段内左右留白，与绘制时的裁剪口径一致，因此 {@code clipped()} 反映画面。
     * 控件不可见或没有候选项时不报节点，调用方无需区分空控件与未实现。</p>
     */
    @Override
    public List<UiLayoutNode> layoutNodes() {
        if (!isVisible() || options.isEmpty()) {
            return List.of();
        }
        List<UiLayoutNode> nodes = new ArrayList<>(options.size());
        for (int i = 0; i < options.size(); i++) {
            UiRect segment = segmentRect(i);
            Component label = options.get(i).label();
            nodes.add(new UiLayoutNode(UiLayoutNode.Kind.CONTROL, segment, label, font.width(label),
                    Math.max(0, segment.width() - LABEL_INSET), isEnabled(), true, List.of()));
        }
        return nodes;
    }

    /** {@inheritDoc} */
    @Override
    public void render(GuiGraphics graphics, Font renderFont, UiPointer incomingPointer) {
        UiPointer pointer = incomingPointer.resolve(this).forTarget(this);
        int mouseX = (int) pointer.x();
        int mouseY = (int) pointer.y();
        if (!isVisible() || options.isEmpty()) {
            return;
        }
        int hovered = isEnabled() && pointer.allowed() ? indexAt(mouseX, mouseY) : -1;
        int chosen = selectedIndex();
        for (int i = 0; i < options.size(); i++) {
            UiRect segment = segmentRect(i);
            int inset = role == UiSurfaceRole.TAB ? theme.editorStyle().tabInset() : 1;
            UiRect surface = inset == 0 ? segment : new UiRect(segment.x() + inset, segment.y(),
                    Math.max(0, segment.width() - inset * 2), segment.height());
            theme.drawSurface(graphics, surface, role, state(i == chosen, i == hovered));
            int color = theme.textColor(isEnabled());
            String label = TextScroll.trimToWidth(renderFont, options.get(i).label().getString(),
                    Math.max(0, segment.width() - LABEL_INSET), TextScroll.DEFAULT_ELLIPSIS);
            graphics.drawString(renderFont, label, segment.x() + Math.max(0, (segment.width() - renderFont.width(label)) / 2),
                    segment.y() + Math.max(0, (segment.height() - renderFont.lineHeight) / 2), color, theme.textShadow());
        }
        if (isFocusVisible()) {
            int index = Math.clamp(navigationIndex, 0, options.size() - 1);
            UiRect segment = segmentRect(index);
            // 焦点指示用深色点：选中段是浅蓝底，白色点在浅蓝底上不可辨
            int dotY = segment.y() + Math.max(0, (segment.height() - FOCUS_DOT_SIZE) / 2);
            int dotX = segment.x() + FOCUS_DOT_INSET;
            graphics.fill(dotX, dotY,
                    dotX + FOCUS_DOT_SIZE, dotY + FOCUS_DOT_SIZE, theme.palette().surfaces().text());
        }
    }

    private UiControlStyle.State state(boolean selected, boolean hovered) {
        if (!isEnabled()) {
            return UiControlStyle.State.DISABLED;
        }
        if (selected) {
            return hovered ? UiControlStyle.State.SELECTED_HOVER : UiControlStyle.State.SELECTED;
        }
        return hovered ? UiControlStyle.State.HOVER : UiControlStyle.State.NORMAL;
    }

    // 选中指定下标并回调
    private boolean select(int index) {
        if (index < 0 || index >= options.size()) {
            return false;
        }
        String next = options.get(index).value();
        if (next.equals(selected)) {
            return true;
        }
        selected = next;
        if (onChanged != null) {
            onChanged.accept(selected);
        }
        return true;
    }

    /** {@inheritDoc} */
    @Override
    public boolean mousePressed(UiInputContext context) {
        double mouseX = context.pointerX();
        double mouseY = context.pointerY();
        int button = context.button();
        if (!isVisible() || !isEnabled() || button != 0) {
            return false;
        }
        int index = indexAt(mouseX, mouseY);
        if (index < 0) return false;
        navigationIndex = index;

        return select(index);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (!canFocus() || !isFocused()) return false;
        int current = Math.clamp(navigationIndex < 0 ? selectedIndex() : navigationIndex, 0, options.size() - 1);
        switch (keyCode) {
            case GLFW.GLFW_KEY_LEFT, GLFW.GLFW_KEY_UP -> navigationIndex = Math.floorMod(current - 1, options.size());
            case GLFW.GLFW_KEY_RIGHT, GLFW.GLFW_KEY_DOWN -> navigationIndex = (current + 1) % options.size();
            case GLFW.GLFW_KEY_HOME -> navigationIndex = 0;
            case GLFW.GLFW_KEY_END -> navigationIndex = options.size() - 1;
            default -> {
                return false;
            }
        }
        UiNarration.focus(this);
        return true;
    }

    /** {@inheritDoc} */
    @Override
    public boolean canFocus() {
        return isVisible() && isEnabled() && !options.isEmpty();
    }

    @Override
    public void focusChanged(boolean next) {
        if (next && (navigationIndex < 0 || navigationIndex >= options.size()))
            navigationIndex = Math.max(0, selectedIndex());
    }

    /** 激活当前导航项，导航本身不改变业务选中。 */
    @Override
    public boolean activate() {
        if (!isVisible() || !isEnabled() || options.isEmpty()) {
            return false;
        }
        int current = Math.max(0, selectedIndex());
        return select(Math.clamp(navigationIndex < 0 ? current : navigationIndex, 0, options.size() - 1));
    }

    @Override
    public @Nullable Component accessibleName() {
        int index = isFocused() && navigationIndex >= 0 ? navigationIndex : selectedIndex();
        if (index < 0) {
            return Component.empty();
        }
        return options.get(index).label();
    }
}
