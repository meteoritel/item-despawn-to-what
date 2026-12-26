package com.meteorite.itemdespawntowhat.client.ui.widget;

import com.meteorite.meteosuikit.api.style.UiControlSkin;
import com.meteorite.meteosuikit.api.style.UiControlPainter;
import com.meteorite.meteosuikit.api.style.UiControlRole;
import com.meteorite.meteosuikit.api.control.UiStatefulWidget;
import com.meteorite.meteosuikit.api.control.UiWidgetShell;
import com.meteorite.meteosuikit.api.input.UiFocusState;
import com.meteorite.meteosuikit.api.style.UiControlStyle;
import com.meteorite.meteosuikit.api.control.UiFooterHost;

import com.meteorite.meteosuikit.api.control.UiTextInput;

import com.meteorite.meteosuikit.api.input.UiPointerHit;
import com.meteorite.meteosuikit.api.input.UiPointer;
import com.meteorite.meteosuikit.api.control.UiScrollView;
import com.meteorite.meteosuikit.api.layout.UiGridMetrics;
import com.meteorite.itemdespawntowhat.client.ui.shared.CatalogSelectionBinding.Mode;
import com.meteorite.itemdespawntowhat.core.api.TaggedId;
import com.meteorite.meteosuikit.api.input.UiInputContext;
import com.meteorite.meteosuikit.api.input.UiInteractionSession;
import com.meteorite.meteosuikit.api.text.TextScroll;
import com.meteorite.meteosuikit.api.text.UiTextMetrics;
import com.meteorite.meteosuikit.api.render.UiIcon;
import com.meteorite.meteosuikit.api.render.UiRenderLayers;
import com.meteorite.meteosuikit.api.geometry.UiRect;
import com.meteorite.meteosuikit.api.layout.UiLayoutNode;
import com.meteorite.meteosuikit.api.layout.UiLayoutSource;
import com.meteorite.meteosuikit.api.render.UiSpinner;
import com.meteorite.itemdespawntowhat.client.ui.shared.RuleDisplayLabels;
import com.meteorite.itemdespawntowhat.client.ui.theme.UiHostTheme;
import com.meteorite.itemdespawntowhat.client.ui.theme.UiHostThemes;
import com.meteorite.itemdespawntowhat.client.ui.theme.UiMarkIcons;
import com.meteorite.itemdespawntowhat.client.ui.theme.UiMarkIcons.Mark;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;

import net.minecraft.Util;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

/**
 * 目录选择页（宿主侧通用控件）：物品、标签、流体等所有注册表目录共用同一套页面样板。
 *
 * <p>页面自上而下两段：搜索框（必要时带范围轮询按钮）、可滚动的条目列表；底部一行由宿主弹窗的按钮行托管
 * （见 {@link UiFooterHost}），从左到右是只画上一页/下一页标记的翻页按钮与页码、状态文字与「清空已选」链接，最右才是弹窗自己的按钮。
 * 条目按「图标 + 名称」逐行排布并按页宽分列，名称超宽时悬停滚动；已选条目整行高亮并在行尾打勾，
 * 键盘方向键移动光标、空格切换选择、Enter 激活、PageUp/PageDown 翻页。</p>
 *
 * <p>悬停提示只给条目本身的信息：显示名与注册名各占一行（宿主附加说明另起一行），按提示宽度换行后再
 * 交给原版定位——原版的单个 Component 重载不处理 `\n`，因此必须用拆行后的列表重载。</p>
 *
 * <p>面板不知道任何目录协议类型：条目、图标与全部本地化文本由宿主提供。搜索与翻页只发出意图回调
 * （宿主据此走既有目录请求链路），快速切换时由宿主丢弃过时响应。</p>
 *
 * <p>条目策略由宿主通过 {@link EntryPolicy} 注入：宿主在分页前按 {@link EntryPolicy#hidden(TaggedId)} 排除
 * 技术性条目与空/流动流体；范围值由宿主视图提供，切换只发出意图回调，
 * 因此页码、总数与可见条目始终一致。宿主每次提供一份 {@link View}，网格从同一快照读取条目和状态。</p>
 */
public final class UiCatalogGrid implements UiStatefulWidget, UiFooterHost, UiLayoutSource {

    /**
     * 交互意图回调：页面只上报意图、不直接改宿主数据，默认实现全部留空，宿主按需覆写。
     * 搜索接受文本、翻页、选择集变化、Enter 或双击条目时分别回调。
     */
    @SuppressWarnings("unused")
    public interface Listener {

        // 搜索意图（每次接受文本变化时发出；过滤缓存由宿主处理）
        default void onSearch(String filter) {
        }

        // 翻页意图：-1 上一页 / +1 下一页
        default void onPageChange(int delta) {
        }

        // 选择变化
        default void onSelectionChanged(List<String> selection) {
        }

        // 激活条目（Enter 或双击）
        default void onActivate(String id) {
        }

        // Enter 确认当前选择；宿主复用弹窗确认按钮的校验与提交动作
        default void onConfirm() {
        }

        default void onScopeChanged(Scope scope) {
        }
    }

    /**
     * 条目范围：只列主分类条目、只列标签或两者同列；范围按钮在此三值间轮询并回写宿主策略。
     */
    public enum Scope {
        ITEM, TAG, BOTH
    }

    /**
     * 条目策略：默认不展示哪些条目，以及是否显示范围控件。
     * <p>宿主在分页前用 {@link #hidden(TaggedId)} 过滤条目；范围值由 {@link View} 提供，页面按钮只发出切换意图。</p>
     */
    public interface EntryPolicy {

        // 该 id 是否属于默认不展示的内容（技术性条目、空与流动流体…）
        boolean hidden(TaggedId reference);

        // 是否出现范围按钮：只有同时存在主分类与标签的目录页才需要
        default boolean scoped() {
            return false;
        }
    }

    /**
     * 一条目录条目：{@code id} 用于选择集与激活回调，{@code icon} 为空时回落文字槽，
     * {@code subLabel} 只供宿主搜索匹配、页面不渲染。
     */
    public record Entry(String id, TaggedId reference, Component label, @Nullable Component subLabel, @Nullable UiIcon icon) {
    }

    /** 内容代次由宿主推进；发布时冻结集合，选择变化保持内容代次。 */
    public record Content(long generation, List<Entry> entries, List<String> selection) {
        /** 冻结本次发布的内容与选择。 */
        public Content {
            entries = List.copyOf(entries);
            selection = List.copyOf(selection);
        }
    }

    /** 页信息与范围；前后页能力由页号和页数派生。 */
    public record Navigation(Scope scope, String filter, int page, int pageCount, @Nullable Component label) { }

    /** 加载、错误与可编辑状态独立于内容发布。 */
    public record Status(boolean loading, boolean enabled, @Nullable Component note, @Nullable Component error) { }

    /** 宿主发布的不可变视图；网格直接读取同一份业务状态。 */
    public record View(Content content, Navigation navigation, Status status) { }

    /**
     * 目录页的宿主本地化文本：搜索/空/加载/错误/选择状态、翻页按钮的标记贴图、
     * 范围按钮的短标签与对应悬停文案、清空链接；{@code withEmpty} 返回仅替换空态文案的副本。
     */
    public record Texts(Component searchHint, Component empty, Component loading, Component error,
                        Component prevPage, Component nextPage, Component selection, Component scopeItem,
                        Component scopeTag, Component scopeBoth, Component scopeItemLabel,
                        Component scopeTagLabel, Component scopeBothLabel, Component clear) {

        // 只替换空结果文案
        public Texts withEmpty(Component next) {
            return new Texts(searchHint, next, loading, error, prevPage, nextPage, selection, scopeItem,
                    scopeTag, scopeBoth, scopeItemLabel, scopeTagLabel, scopeBothLabel, clear);
        }
    }

    // 工具栏（搜索框 + 显示全部开关）
    private static final int TOOLBAR_HEIGHT = 16;
    // 底部状态下标与翻页按钮
    private static final int FOOTER_HEIGHT = 16;
    // 列表行高：与原版物品图标同高，图标正好放得下
    private static final int ROW_HEIGHT = 16;
    // 一列至少这么宽才拆下一列；越窄名称越难读
    private static final int MIN_COLUMN_WIDTH = 132;
    private static final int MAX_COLUMNS = 3;
    // 图标槽与图标、文字之间的间距
    private static final int ICON_BOX = 16;
    private static final int ICON_GAP = 5;
    private static final int PADDING_X = 3;
    // 行尾标记（不可用 / 已选勾）的保留宽度
    private static final int MARK_WIDTH = 10;
    // 列表内凹面板的边框与滚动条
    private static final int LIST_BORDER = 2;
    // 翻页按钮固定宽度、页码与清空链接的左右内边距、页码栏最小宽度
    private static final int PAGER_PADDING = 8;
    private static final int PAGER_SYMBOL_WIDTH = 14;
    private static final int PAGE_LABEL_MIN_WIDTH = 30;
    // 工具栏范围按钮：一个按钮轮询「只主分类 → 只标签 → 一起」，按钮上写当前范围的短标签、完整文案进悬停说明
    private static final int SCOPE_SIDE_PADDING = 4;
    // 范围按钮的标签与前进箭头间距：与 UiButton 轮询样式的图标间距保持同一口径
    private static final int SCOPE_ARROW_GAP = 3;
    // 滚动条宽度随主题变化，抓取区向外扩展，滑块保留最小高度。
    private static final int SCROLLBAR_GRAB_MARGIN = 3;
    private static final int MIN_SCROLL_THUMB = 8;
    // 悬停提示的换行宽度：超过就折行，避免一条横穿整屏
    // 状态块之间的分隔符
    private static final String STATUS_SEPARATOR = "  ·  ";
    // 翻页按钮之间的间距
    private static final int GAP = 2;
    // 滚轮一格的滚动行数：页面最多 200 条，一格一行太慢
    private static final int WHEEL_ROWS = 3;

    private final Font font;
    private final Mode selectionMode;
    private final Texts texts;
    private final Listener listener;
    private final UiTextInput search;
    private View view = new View(new Content(0, List.of(), List.of()),
            new Navigation(Scope.BOTH, "", 0, 0, null), new Status(false, true, null, null));
    // 行标签文本缓存：条目对象由宿主目录缓存持有，命中时不再把 Component 逐帧取成 String
    private final Map<Entry, String> rowLabels = new IdentityHashMap<>();
    private @Nullable Object rowLabelsLanguage;

    private @Nullable EntryPolicy policy;
    private @Nullable Runnable onRetry;
    private Function<String, Component> tooltipSuffix = ignored -> null;
    private Function<String, @Nullable Component> unavailableReason = ignored -> null;

    private final UiWidgetShell shell = new UiWidgetShell(this, this::invalidateInteraction);
    private UiRect toolbarRect = new UiRect(0, 0, 0, 0);
    private UiRect searchRect = new UiRect(0, 0, 0, 0);
    private UiRect scopeRect = new UiRect(0, 0, 0, 0);
    private UiRect listRect = new UiRect(0, 0, 0, 0);
    private UiRect cellsRect = new UiRect(0, 0, 0, 0);
    private UiGridMetrics grid = new UiGridMetrics(1, 1, ROW_HEIGHT, 0, 0);
    // 内容几何只随条目数或列配置重建，绘制不逐格分配矩形。
    private List<UiRect> cellBounds = List.of();
    private UiRect footerRect = new UiRect(0, 0, 0, 0);
    private UiRect statusRect = new UiRect(0, 0, 0, 0);
    private UiRect prevRect = new UiRect(0, 0, 0, 0);
    private UiRect nextRect = new UiRect(0, 0, 0, 0);
    private UiRect pageRect = new UiRect(0, 0, 0, 0);
    private UiRect clearRect = new UiRect(0, 0, 0, 0);

    // 弹窗按钮行让出的空间：底部高度与右侧宽度（0 表示自己占满整行）
    private int footerReservedHeight;
    private int footerReservedRight;

    // 上一次布局的输入签名：输入全等时不再重建底栏/列表矩形，也不重测文本宽度
    private boolean layoutApplied;
    private int layoutX;
    private int layoutY;
    private int layoutWidth;
    private int layoutHeight;
    private int layoutFooterRight;
    private int layoutFooterHeight;
    private int layoutPage;
    private int layoutPageCount;
    private boolean layoutScoped;
    private @Nullable Object layoutPolicy;
    private @Nullable Object layoutLanguage;
    // 页码文本：页码与总页数才决定内容，缓存后布局与绘制都不再每帧构造 Component；
    // 初值对应尚未接纳目录结果时的第一页。
    private String pageNumber = "1";

    // 状态文案缓存：只有真实依赖（错误/加载/空结果/页码标签/附加说明/已选数/语言）变化才重建
    private @Nullable Component statusTextCache;
    private @Nullable Component statusTextError;
    private boolean statusTextExplicitLoading;
    private long statusTextEntriesVersion = -1;
    private @Nullable Component statusTextPageLabel;
    private @Nullable Component statusTextNote;
    private int statusTextSelection = -1;
    private @Nullable Object statusTextLanguage;

    // 底栏三处文本的裁剪结果：来源文本或可用宽度不变时不再逐字符测宽
    private String statusTrimmed = "";
    private @Nullable Component statusTrimmedSource;
    private int statusTrimmedWidth = -1;
    private int statusTrimmedOffset = -1;
    private String pageTrimmed = "";
    private String pageTrimmedSource = "";
    private int pageTrimmedWidth = -1;
    private String clearTrimmed = "";
    private @Nullable Object clearTrimmedLanguage;
    private int clearTrimmedWidth = -1;

    // 焦点格矩形按值复用：静止帧不重复分配
    private UiRect focusedCellRect = new UiRect(0, 0, 0, 0);

    private boolean searchActive;
    private final UiScrollView scroll = new UiScrollView();
    private final UiTextMetrics textMetrics = new UiTextMetrics();
    private int cursor = -1;
    private int hoveredIndex = -1;
    private int hoverScrollTicks;

    // 注入的宿主主题
    private final UiHostTheme theme;
    private long layoutThemeRevision = -1;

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
    /** 推进目录滚动阻尼动画。 */
    @Override public void advanceFrame(long nowMillis) {
        if (isVisible()) {
            scroll.advanceFrame(nowMillis);
            search.advanceFrame(nowMillis);
        }
    }
    /** 作用域退出时停稳滚动并结清搜索框输入。 */
    @Override public void scopeExited(UiInteractionSession.EndReason reason) {
        scroll.scopeExited(reason);
        search.scopeExited(reason);
    }

    private void invalidateInteraction(UiInteractionSession.EndReason reason) {
        scroll.scopeExited(reason);
    }

    /** 装配目录交互；selectionMode 由结果接收端按本次操作声明，打开后保持固定。 */
    public UiCatalogGrid(UiHostTheme theme, Font font, Mode selectionMode, Texts texts, Listener listener) {
        this.theme = UiHostThemes.require(theme);
        scroll.setTheme(this.theme.themeSupplier());
        // 像素级对齐：滚轮目标经阻尼平滑推进，不吸附到整行边界
        scroll.setPolicy(new UiScrollView.Policy(1, MIN_SCROLL_THUMB, SCROLLBAR_GRAB_MARGIN, true, true));
        scroll.setStep(WHEEL_ROWS * ROW_HEIGHT);
        scroll.setScrollbarVisible(true);
        this.font = Objects.requireNonNull(font, "font");
        this.selectionMode = Objects.requireNonNull(selectionMode);
        this.texts = Objects.requireNonNull(texts, "texts");
        this.listener = Objects.requireNonNull(listener, "listener");
        this.search = new UiTextInput(this.theme.themeSupplier(), font, texts.searchHint());
        this.search.setMaxLength(128);
        this.search.setAccessibleName(texts.searchHint());
        this.search.setOnValueChanged(() -> {
            scroll.setOffset(0);
            cursor = -1;
            listener.onSearch(search.value().trim());
        });
        this.search.setOnCommit(value -> {
            searchActive = false;
            search.focusState().clear();
            listener.onSearch(value == null ? "" : value.trim());
        });
        this.search.setOnCancel(() -> {
            searchActive = false;
            search.focusState().clear();
            search.clear();
            listener.onSearch("");
        });
    }

    /** 装配固定条目策略；业务状态由宿主显式发布。 */
    public void configure(EntryPolicy entryPolicy, Function<String, @Nullable Component> reason) {
        policy = Objects.requireNonNull(entryPolicy);
        unavailableReason = Objects.requireNonNull(reason);
    }

    private List<Entry> entries() { return view.content().entries(); }
    private List<String> selection() { return view.content().selection(); }
    private boolean isSelected(String id) { return selection().contains(id); }
    private boolean canPrev() { return view.navigation().page() > 0; }
    private boolean canNext() { return view.navigation().page() + 1 < view.navigation().pageCount(); }

    public void setOnRetry(@Nullable Runnable retry) {
        onRetry = retry;
    }

    public void setTooltipSuffix(Function<String, Component> suffix) {
        tooltipSuffix = suffix == null ? ignored -> null : suffix;
    }

    @Override
    public UiCatalogGrid setEnabled(boolean nextEnabled) {
        shell.setEnabled(nextEnabled);
        if (!nextEnabled && searchActive) {
            searchActive = false;
            search.focusState().clear();
        }
        return this;
    }

    /** 隐藏时结束当前交互并退出焦点序列，恢复显示保留内容。 */
    public UiCatalogGrid setVisible(boolean nextVisible) {
        shell.setVisible(nextVisible);
        search.setVisible(nextVisible);
        return this;
    }

    @Override
    public void setBounds(int x, int y, int width, int height) {
        layout(x, y, width, height);
    }

    /** 弹窗按钮行托管底部内容：按按钮实际占用的右侧宽度与行高重新布局，不为此多占一行 */
    @Override
    public void setFooterReserved(int right, int height) {
        if (right == footerReservedRight && height == footerReservedHeight) {
            return;
        }
        footerReservedRight = right;
        footerReservedHeight = height;
        layout(bounds().x(), bounds().y(), bounds().width(), bounds().height());
    }

    // 统一布局：工具栏、列表内凹面板、底部状态下标与翻页按钮都在这里定位。
    // 外框、弹窗、翻页、范围、策略、语言或主题变化时才重算布局。
    private void layout(int x, int y, int width, int height) {
        int nextWidth = Math.max(0, width);
        int nextHeight = Math.max(0, height);
        boolean nextScoped = scoped();
        Object language = Language.getInstance();
        if (layoutApplied && layoutX == x && layoutY == y && layoutWidth == nextWidth
                && layoutHeight == nextHeight && layoutFooterRight == footerReservedRight
                && layoutFooterHeight == footerReservedHeight && layoutPage == view.navigation().page()
                && layoutPageCount == view.navigation().pageCount() && layoutScoped == nextScoped && layoutPolicy == policy
                && layoutLanguage == language && layoutThemeRevision == theme.revision()) {
            return;
        }
        layoutThemeRevision = theme.revision();
        shell.setBounds(x, y, nextWidth, nextHeight);
        int w = bounds().width();
        int h = bounds().height();
        int toolbarHeight = Math.min(TOOLBAR_HEIGHT, h);
        this.toolbarRect = new UiRect(x, y, w, toolbarHeight);
        int scopeWidth = scoped() ? scopeButtonWidth() : 0;
        int searchWidth = Math.max(1, w - (scopeWidth > 0 ? scopeWidth + GAP : 0));
        this.searchRect = new UiRect(x, y, searchWidth, toolbarHeight);
        search.setBounds(searchRect.x(), searchRect.y(), Math.max(1, searchRect.width()), searchRect.height());
        // 范围轮询按钮贴右：显示当前范围短标签，点击切到下一个
        this.scopeRect = new UiRect(x + Math.max(0, w - scopeWidth), y, scopeWidth, toolbarHeight);

        // 底部行由弹窗按钮行托管时用自己的高度，否则占满自身底部；右侧让出的宽度归按钮
        int footerHeight = footerReservedHeight > 0 ? footerReservedHeight
                : Math.clamp(h - toolbarHeight, 0, FOOTER_HEIGHT);
        int footerWidth = Math.max(0, w - footerReservedRight);
        this.footerRect = new UiRect(x, y + h - footerHeight, footerWidth, footerHeight);
        int listTop = toolbarRect.bottom() + GAP;
        int listHeight = Math.max(0, footerRect.y() - GAP - listTop);
        this.listRect = new UiRect(x, listTop, w, listHeight);
        int cellWidth = Math.max(0, listRect.width() - LIST_BORDER * 2 - scroll.scrollbarWidth());
        this.cellsRect = new UiRect(listRect.x() + LIST_BORDER, listRect.y() + LIST_BORDER, cellWidth,
                Math.max(0, listRect.height() - LIST_BORDER * 2));
        int columns = Math.clamp(cellsRect.width() / MIN_COLUMN_WIDTH, 1, MAX_COLUMNS);
        int columnWidth = Math.max(1, cellsRect.width() / columns);
        if (grid.columns() != columns || grid.cellWidth() != columnWidth) {
            grid = new UiGridMetrics(columns, columnWidth, ROW_HEIGHT, 0, 0);
            cellBounds = List.of();
        }
        scroll.setViewport(cellsRect.x(), cellsRect.y(), cellsRect.width() + scroll.scrollbarWidth(), cellsRect.height());

        // 翻页在最左：标记按钮 + 页码；其后是状态文字；最右留给「清空已选」
        int buttonHeight = Math.min(theme.rowHeight(), footerRect.height());
        int buttonY = footerRect.y() + Math.max(0, (footerRect.height() - buttonHeight) / 2);
        int pageWidth = Math.clamp(font.width(pageNumber) + PAGER_PADDING, PAGE_LABEL_MIN_WIDTH,
                Math.max(PAGE_LABEL_MIN_WIDTH, footerWidth / 3));
        this.prevRect = new UiRect(x, buttonY, PAGER_SYMBOL_WIDTH, buttonHeight);
        this.pageRect = new UiRect(prevRect.right() + GAP, buttonY, pageWidth, buttonHeight);
        this.nextRect = new UiRect(pageRect.right() + GAP, buttonY, PAGER_SYMBOL_WIDTH, buttonHeight);
        int tailX = nextRect.right() + GAP * 3;
        int tailWidth = Math.max(0, footerRect.right() - tailX);
        // 清空链接的位置与选中项无关地预留出来，选择变化时不触发重新布局
        int clearWidth = Math.min(font.width(texts.clear().getString()) + PAGER_PADDING, tailWidth);
        this.clearRect = new UiRect(footerRect.right() - clearWidth, footerRect.y(), clearWidth,
                footerRect.height());
        this.statusRect = new UiRect(tailX, footerRect.y(), Math.max(0, clearRect.x() - GAP - tailX),
                footerRect.height());
        clampScroll();
        layoutX = x;
        layoutY = y;
        layoutWidth = nextWidth;
        layoutHeight = nextHeight;
        layoutFooterRight = footerReservedRight;
        layoutFooterHeight = footerReservedHeight;
        layoutPage = view.navigation().page();
        layoutPageCount = view.navigation().pageCount();
        layoutScoped = nextScoped;
        layoutPolicy = policy;
        layoutLanguage = language;
        layoutApplied = true;
    }

    // 是否出现范围按钮：只有同时存在主分类与标签的目录页才需要
    private boolean scoped() {
        return policy != null && policy.scoped();
    }

    // 范围轮询顺序：只主分类 → 只标签 → 一起
    private static Scope nextScope(Scope current) {
        return switch (current) {
            case ITEM -> Scope.TAG;
            case TAG -> Scope.BOTH;
            case BOTH -> Scope.ITEM;
        };
    }

    private Component scopeText(Scope scope) {
        return switch (scope) {
            case ITEM -> texts.scopeItem();
            case TAG -> texts.scopeTag();
            case BOTH -> texts.scopeBoth();
        };
    }

    // 按钮上的短标签：只写当前能搜到哪类条目，点击后整词替换
    private Component scopeLabel(Scope scope) {
        return switch (scope) {
            case ITEM -> texts.scopeItemLabel();
            case TAG -> texts.scopeTagLabel();
            case BOTH -> texts.scopeBothLabel();
        };
    }

    // 按钮宽度取三种短标签里最宽的一个：切范围时搜索框不跟着抖动
    private int scopeButtonWidth() {
        int widest = Math.max(font.width(scopeLabel(Scope.ITEM).getString()),
                Math.max(font.width(scopeLabel(Scope.TAG).getString()),
                        font.width(scopeLabel(Scope.BOTH).getString())));
        return widest + SCOPE_SIDE_PADDING * 2 + Mark.NEXT.width() + SCOPE_ARROW_GAP;
    }

    /** 在输入命中和呈现前接纳快照；选择或资格变化保留列表位置。 */
    public void applyView(View next) {
        View previous = view;
        Navigation navigation = next.navigation();
        Navigation before = previous.navigation();
        boolean reset = navigation.page() != before.page() || navigation.scope() != before.scope()
                || !navigation.filter().equals(before.filter());
        boolean contentChanged = next.content().generation() != previous.content().generation();
        String focusedId = cursor >= 0 && cursor < entries().size() ? entries().get(cursor).id() : null;
        view = next;
        if (contentChanged) {
            rowLabels.clear();
            rowLabelsLanguage = null;
            hoveredIndex = -1;
            hoverScrollTicks = 0;
            cursor = focusedId == null ? -1 : indexOf(focusedId);
            clampCursor();
        }
        if (reset) {
            scroll.setOffset(0);
            cursor = -1;
            hoveredIndex = -1;
        }
        if (contentChanged || reset) clampScroll();
        if (navigation.page() != before.page() || navigation.pageCount() != before.pageCount())
            pageNumber = pageNumberText(navigation.page(), navigation.pageCount());
        setEnabled(next.status().enabled());
        if (!navigation.equals(before) || layoutLanguage != Language.getInstance()) {
            layout(bounds().x(), bounds().y(), bounds().width(), bounds().height());
        }
    }

    private int indexOf(String id) {
        for (int index = 0; index < entries().size(); index++) {
            if (entries().get(index).id().equals(id)) return index;
        }
        return -1;
    }

    // ---- 网格几何 ----

    private int columns() {
        return grid.columns();
    }

    private int columnWidth() {
        return grid.cellWidth();
    }

    private int visibleRows() {
        return Math.max(1, cellsRect.height() / ROW_HEIGHT);
    }

    private int rowCount() {
        return grid.rowCount(entries().size());
    }

    private int firstVisibleRow() {
        return scroll.offset() / ROW_HEIGHT;
    }

    // 非整行偏移时底部可能露出下一行的上半部分，绘制与预热都要覆盖这一行
    private int lastVisibleRow() {
        double contentBottom = scroll.offset() + scroll.viewport().height();
        return Math.min(rowCount(), (int) Math.ceil(contentBottom / ROW_HEIGHT));
    }

    private void clampScroll() {
        if (cellBounds.size() != entries().size()) {
            List<UiRect> cells = new ArrayList<>(entries().size());
            for (int index = 0; index < entries().size(); index++) cells.add(grid.cellBounds(index));
            cellBounds = List.copyOf(cells);
        }
        scroll.setContentHeight(grid.contentHeight(entries().size()));
    }

    private void clampCursor() {
        cursor = entries().isEmpty() ? -1 : Math.clamp(Math.max(0, cursor), 0, entries().size() - 1);
        ensureCursorVisible();
    }

    private void ensureCursorVisible() {
        if (cursor < 0) {
            return;
        }
        clampScroll();
        scroll.ensureVisibleSmoothly(cellBounds.get(cursor));
    }

    // 焦点格矩形按值复用：每帧最多一个焦点格，静止帧不重复分配
    private UiRect focusRect(int x, int y) {
        int width = columnWidth();
        if (focusedCellRect.x() != x || focusedCellRect.y() != y
                || focusedCellRect.width() != width || focusedCellRect.height() != ROW_HEIGHT) {
            focusedCellRect = new UiRect(x, y, width, ROW_HEIGHT);
        }
        return focusedCellRect;
    }

    // 纯查表：不做任何状态写入，供命中与 tooltip 复用
    private int cellIndexAt(double mouseX, double mouseY) {
        if (!cellsRect.contains(mouseX, mouseY)) {
            return -1;
        }
        var contentY = scroll.hitContentY(mouseX, mouseY);
        return contentY.isEmpty() ? -1
                : grid.indexAt(scroll.toContentX(mouseX), contentY.getAsDouble(), entries().size());
    }

    // 每帧推进悬停行与名称滚动计时，指针换行立刻回到起点
    private void updateHoverIndex(int index) {
        if (index != hoveredIndex) {
            hoveredIndex = index;
            hoverScrollTicks = 0;
        } else if (hoveredIndex >= 0) {
            hoverScrollTicks++;
        }
    }

    // ---- 渲染 ----

    /** 导出搜索和当前页可见目录行，几何复用绘制的列宽与滚动行。 */
    @Override
    public List<UiLayoutNode> layoutNodes() {
        if (!isVisible()) { return List.of(); }
        List<UiLayoutNode> nodes = new ArrayList<>(search.layoutNodes());
        int columns = columns();
        int last = lastVisibleRow();
        for (int row = firstVisibleRow(); row < last; row++) {
            for (int column = 0; column < columns; column++) {
                int index = row * columns + column;
                if (index >= entries().size()) { break; }
                Component label = rowLabel(entries().get(index));
                UiRect rect = scroll.toScreen(cellBounds.get(index)).intersect(cellsRect);
                if (rect.height() <= 0) continue;
                nodes.add(new UiLayoutNode(UiLayoutNode.Kind.ROW, rect, label, font.width(label), rect.width(),
                        isEnabled() && !view.status().loading(), true, List.of()));
            }
        }
        return List.copyOf(nodes);
    }

    /** {@inheritDoc} */
    @Override
    public void render(GuiGraphics graphics, Font renderFont, UiPointer incomingPointer) {
        UiPointer pointer = incomingPointer.resolve(this).forTarget(this);
        prepareIcons();
        if (pointer.allowed()) updateHoverIndex(pointer.hit() == null ? -1 : pointer.hit().rowIndex(this));
        else { hoveredIndex = -1; hoverScrollTicks = 0; }
        drawToolbar(graphics, pointer);
        drawList(graphics);
        scroll.renderScrollbar(graphics, pointer);
        drawFooter(graphics, pointer);
    }

    private void prepareIcons() {
        if (cellsRect.width() <= 0 || cellsRect.height() <= 0) return;
        int columns = columns();
        int from = Math.max(0, firstVisibleRow() - 1) * columns;
        int to = Math.min(entries().size(), (lastVisibleRow() + 1) * columns);
        for (int index = from; index < to; index++) {
            UiIcon icon = entries().get(index).icon();
            if (icon != null) icon.prepare();
        }
    }

    private void drawToolbar(GuiGraphics graphics, UiPointer pointer) {
        search.render(graphics, font, pointer);
        drawScopeButton(graphics, pointer);
        theme.drawDivider(graphics, toolbarRect.x(), toolbarRect.bottom(), toolbarRect.width());
    }

    // 范围轮询按钮显示当前范围短标签，标签右侧带前进箭头，点击切到下一个，完整说明只进悬停提示
    private void drawScopeButton(GuiGraphics graphics, UiPointer pointer) {
        if (policy == null || !policy.scoped() || scopeRect.width() <= 0) {
            return;
        }
        boolean hovered = isEnabled() && pointer.contains(scopeRect);
        UiControlSkin button = theme.inlineButtons().controlSkin(UiControlRole.SECONDARY);
        paintButton(graphics, scopeRect, button, isEnabled(), hovered);
        String label = scopeLabel(view.navigation().scope()).getString();
        int labelWidth = font.width(label);
        // 按钮宽度按最宽标签预留，标签与箭头因此总能整体居中放下
        int contentWidth = labelWidth + Mark.NEXT.width() + SCOPE_ARROW_GAP;
        int x = scopeRect.x() + Math.max(0, (scopeRect.width() - contentWidth) / 2);
        graphics.drawString(font, label, x,
                scopeRect.y() + Math.max(0, (scopeRect.height() - font.lineHeight) / 2),
                isEnabled() ? button.textColor() : button.disabledTextColor(), theme.textShadow());
        UiIcon arrow = UiMarkIcons.icon(Mark.NEXT,
                isEnabled() ? theme.palette().surfaces().secondaryText() : theme.palette().surfaces().disabledText());
        arrow.render(graphics, x + labelWidth + SCOPE_ARROW_GAP,
                scopeRect.y() + Math.max(0, (scopeRect.height() - arrow.height()) / 2));
    }

    private void drawList(GuiGraphics graphics) {
        if (listRect.width() > 0 && listRect.height() > 0) {
            theme.drawInset(graphics, listRect);
        }
        if (cellsRect.width() > 0 && cellsRect.height() > 0) {
            UiRenderLayers.enableScissor(graphics, cellsRect);
            try {
                int columns = columns();
                int lastRow = lastVisibleRow();
                for (int row = firstVisibleRow(); row < lastRow; row++) {
                    int index = row * columns;
                    for (int col = 0; col < columns; col++, index++) {
                        if (index >= entries().size()) {
                            break;
                        }
                        UiRect cell = cellBounds.get(index);
                        drawRow(graphics, entries().get(index), cellsRect.x() + cell.x(), scroll.toScreenY(cell.y()),
                                row, index == hoveredIndex, isFocusVisible() && index == cursor);
                    }
                }
            } finally {
                UiRenderLayers.disableScissor(graphics);
            }
        }
    }

    // 一行 = 图标 + 名称；已选整行高亮并在行尾打勾，悬停行名称超宽时滚动
    private void drawRow(GuiGraphics graphics, Entry entry, int cellX, int cellY, int row, boolean hovered,
                         boolean cursorAt) {
        boolean chosen = isSelected(entry.id());
        boolean unavailable = unavailableReason.apply(entry.id()) != null;
        int cellRight = cellX + columnWidth();
        var colors = theme.palette().controls();
        if (!isEnabled()) {
            graphics.fill(cellX, cellY, cellRight, cellY + ROW_HEIGHT, colors.listRowDisabled());
        } else if (chosen) {
            theme.drawSelection(graphics, new UiRect(cellX, cellY, columnWidth(), ROW_HEIGHT));
        } else {
            int fill = row % 2 == 0 ? colors.listRowEven() : colors.listRowOdd();
            graphics.fill(cellX, cellY, cellRight, cellY + ROW_HEIGHT, fill);
            if (hovered) {
                graphics.fill(cellX, cellY, cellRight, cellY + ROW_HEIGHT, colors.controlHover());
            }
        }

        if (entry.icon() != null) {
            drawIcon(graphics, entry.icon(), cellX + PADDING_X, cellY);
        }
        int textX = cellX + PADDING_X + ICON_BOX + ICON_GAP;
        int textWidth = Math.max(0, cellRight - MARK_WIDTH - textX);
        String label = rowLabelText(entry);
        int color = isEnabled() && !unavailable ? theme.palette().surfaces().text() : theme.palette().surfaces().disabledText();
        int textY = cellY + Math.max(0, (ROW_HEIGHT - font.lineHeight) / 2);
        TextScroll.drawWithEllipsis(graphics, font, label, textMetrics.measure(font, label).width(), textX, textY,
                textWidth, color, isEnabled() && hovered, hovered ? hoverScrollTicks : 0, false, theme.textShadow());
        if (unavailable) {
            drawRowMark(graphics, Mark.UNAVAILABLE, theme.palette().status().warning(), cellRight, cellY);
        } else if (chosen) {
            drawRowMark(graphics, Mark.CHECK, theme.palette().controls().accentPressed(), cellRight, cellY);
        }
        if (cursorAt) {
            shell.renderFocusOutline(graphics, focusRect(cellX, cellY), theme.themeSupplier());
        }
    }

    // 行标签文本：语言变化会让本地化名称整批失效，其余情况按条目身份复用上一次结果
    private String rowLabelText(Entry entry) {
        Object language = Language.getInstance();
        if (rowLabelsLanguage != language) {
            rowLabels.clear();
            rowLabelsLanguage = language;
        }
        String cached = rowLabels.get(entry);
        if (cached != null) {
            return cached;
        }
        String text = rowLabel(entry).getString();
        rowLabels.put(entry, text);
        return text;
    }

    // 标签名称由共用方法生成，避免目录行和标签快照各添加一次前缀。
    private static Component rowLabel(Entry entry) {
        Component label = entry.label() == null ? Component.literal(entry.id()) : entry.label();
        return entry.reference().tag() ? RuleDisplayLabels.tagLabel(entry.reference()) : label;
    }

    // 图标槽固定 16 像素：比槽更大的贴图按比例缩到槽内，避免压到上下相邻行
    private void drawIcon(GuiGraphics graphics, UiIcon icon, int x, int rowY) {
        int size = Math.max(icon.width(), icon.height());
        int y = rowY + Math.max(0, (ROW_HEIGHT - icon.height()) / 2);
        if (size <= ICON_BOX) {
            icon.render(graphics, x + Math.max(0, (ICON_BOX - icon.width()) / 2), y, theme.themeSupplier());
            return;
        }
        float scale = ICON_BOX / (float) size;
        graphics.pose().pushPose();
        try {
            graphics.pose().translate(x, rowY + (ROW_HEIGHT - ICON_BOX) / 2F, 0F);
            graphics.pose().scale(scale, scale, 1F);
            icon.render(graphics, 0, 0, theme.themeSupplier());
        } finally {
            graphics.pose().popPose();
        }
    }

    // 行尾标记：在 MARK_WIDTH 宽的行尾槽与 ROW_HEIGHT 行高内居中
    private void drawRowMark(GuiGraphics graphics, Mark mark, int color, int cellRight, int rowY) {
        UiIcon icon = UiMarkIcons.icon(mark, color);
        icon.render(graphics, cellRight - MARK_WIDTH + (MARK_WIDTH - icon.width()) / 2,
                rowY + (ROW_HEIGHT - icon.height()) / 2);
    }

    private void drawFooter(GuiGraphics graphics, UiPointer pointer) {
        if (footerRect.height() <= 0) {
            return;
        }
        theme.drawDivider(graphics, bounds().x(), footerRect.y() - 1, bounds().width());
        Component status = statusText();
        boolean busy = view.status().loading() && view.status().error() == null;
        if (busy) {
            UiSpinner.render(graphics, statusRect.x(), statusRect.y() + Math.max(0, (statusRect.height() - 10) / 2),
                    Util.getMillis(), theme.secondaryTextColor());
        }
        int textOffset = busy ? 14 : 0;
        String trimmed = trimmedStatus(status, Math.max(0, statusRect.width() - textOffset), textOffset);
        graphics.drawString(font, trimmed, statusRect.x() + textOffset,
                statusRect.y() + Math.max(0, (statusRect.height() - font.lineHeight) / 2),
                view.status().error() != null ? theme.palette().controls().danger() : theme.palette().surfaces().secondaryText(), theme.textShadow());
        if (canClear()) {
            boolean hovered = pointer.contains(clearRect);
            int color = hovered ? theme.palette().controls().accentPressed() : theme.palette().controls().link();
            String link = trimmedClear(Math.max(1, clearRect.width()));
            int clearY = clearRect.y() + Math.max(0, (clearRect.height() - font.lineHeight) / 2);
            graphics.drawString(font, link, clearRect.x(), clearY, color, theme.textShadow());
            graphics.fill(clearRect.x(), clearY + font.lineHeight - 1, clearRect.x() + font.width(link),
                    clearY + font.lineHeight, color);
        }
        drawPagerButton(graphics, prevRect, Mark.PREVIOUS, canPrev() && isEnabled(), pointer);
        drawPagerButton(graphics, nextRect, Mark.NEXT, canNext() && isEnabled(), pointer);
        String pages = trimmedPage(Math.max(1, pageRect.width()));
        graphics.drawString(font, pages,
                pageRect.x() + Math.max(0, (pageRect.width() - font.width(pages)) / 2),
                pageRect.y() + Math.max(0, (pageRect.height() - font.lineHeight) / 2),
                theme.palette().surfaces().text(), theme.textShadow());
    }

    private void drawPagerButton(GuiGraphics graphics, UiRect rect, Mark mark, boolean allowed, UiPointer pointer) {
        if (rect.width() <= 0 || rect.height() <= 0) {
            return;
        }
        boolean enabled = isEnabled() && allowed;
        UiControlSkin button = theme.controlSkin(UiControlRole.SECONDARY);
        paintButton(graphics, rect, button, enabled, pointer.contains(rect));
        UiIcon icon = UiMarkIcons.icon(mark,
                enabled ? button.textColor() : button.disabledTextColor());
        icon.render(graphics, rect.x() + Math.max(0, (rect.width() - icon.width()) / 2),
                rect.y() + Math.max(0, (rect.height() - icon.height()) / 2));
    }

    private static void paintButton(GuiGraphics graphics, UiRect bounds, UiControlSkin skin, boolean enabled, boolean hovered) {
        UiControlStyle.State state = hovered ? UiControlStyle.State.HOVER : UiControlStyle.State.NORMAL;
        if (!enabled) {
            state = UiControlStyle.State.DISABLED;
        }
        skin.painter().paint(graphics, new UiControlPainter.Frame(bounds, skin.style(), state, false));
    }

    // 底部状态：错误 > 加载 > 空结果；正常时是「分组标签 · 总数 · 已选」，页码由翻页按钮旁的分子分母承担。
    // 文案只随内容代次、状态、选择数与语言变化重新组合。
    private Component statusText() {
        Object language = Language.getInstance();
        if (statusTextCache != null && statusTextLanguage == language
                && Objects.equals(statusTextError, view.status().error())
                && statusTextExplicitLoading == view.status().loading()
                && statusTextEntriesVersion == view.content().generation()
                && Objects.equals(statusTextPageLabel, view.navigation().label()) && Objects.equals(statusTextNote, view.status().note())
                && statusTextSelection == selection().size()) {
            return statusTextCache;
        }
        Component text = buildStatusText();
        statusTextCache = text;
        statusTextError = view.status().error();
        statusTextExplicitLoading = view.status().loading();
        statusTextEntriesVersion = view.content().generation();
        statusTextPageLabel = view.navigation().label();
        statusTextNote = view.status().note();
        statusTextSelection = selection().size();
        statusTextLanguage = language;
        return text;
    }

    private Component buildStatusText() {
        if (view.status().error() != null) {
            return texts.error().copy().append(" ").append(view.status().error());
        }
        if (view.status().loading()) {
            return texts.loading();
        }
        if (entries().isEmpty() && view.navigation().label() == null && view.status().note() == null) {
            return texts.empty();
        }
        Component text = Component.empty();
        if (view.navigation().label() != null) {
            text = text.copy().append(view.navigation().label());
        }
        if (view.status().note() != null) {
            text = appendStatus(text, view.status().note());
        }
        text = appendStatus(text, texts.selection().copy().append(" " + selection().size()));
        return entries().isEmpty() ? appendStatus(text, texts.empty()) : text;
    }

    // 状态块之间统一一个分隔符，首个块不带
    private static Component appendStatus(Component text, Component part) {
        return text.getString().isEmpty() ? part.copy() : text.copy().append(STATUS_SEPARATOR).append(part);
    }

    // 页码文本：纯字符串，布局测宽与底栏绘制共用，不再每帧构造 Component
    private static String pageNumberText(int page, int pageCount) {
        return (page + 1) + (pageCount > 0 ? "/" + pageCount : "");
    }

    // 宿主每帧重配状态文案时（例如黑名单页码标签）文本未变就保留旧实例，
    // 状态文案缓存因此可以按实例身份判断，避免逐帧重建 Component。

    // 状态文本裁剪结果按「来源 Component + 可用宽度 + 加载图标偏移」缓存
    private String trimmedStatus(Component status, int width, int offset) {
        if (statusTrimmedSource == status && statusTrimmedWidth == width && statusTrimmedOffset == offset) {
            return statusTrimmed;
        }
        statusTrimmed = TextScroll.trimToWidth(font, status.getString(), width, TextScroll.DEFAULT_ELLIPSIS);
        statusTrimmedSource = status;
        statusTrimmedWidth = width;
        statusTrimmedOffset = offset;
        return statusTrimmed;
    }

    // 页码文本裁剪结果按「页码文本 + 页码按钮宽度」缓存
    private String trimmedPage(int width) {
        if (pageTrimmedWidth == width && pageTrimmedSource.equals(pageNumber)) {
            return pageTrimmed;
        }
        pageTrimmed = TextScroll.trimToWidth(font, pageNumber, width);
        pageTrimmedSource = pageNumber;
        pageTrimmedWidth = width;
        return pageTrimmed;
    }

    // 清空链接裁剪结果按「语言 + 链接区宽度」缓存；语言变化后链接文案与宽度都会变
    private String trimmedClear(int width) {
        Object language = Language.getInstance();
        if (clearTrimmedWidth == width && clearTrimmedLanguage == language) {
            return clearTrimmed;
        }
        clearTrimmed = TextScroll.trimToWidth(font, texts.clear().getString(), width);
        clearTrimmedLanguage = language;
        clearTrimmedWidth = width;
        return clearTrimmed;
    }

    private boolean canClear() {
        return isEnabled() && !selection().isEmpty();
    }

    /** {@inheritDoc} */
    @Override
    public boolean mousePressed(UiInputContext context) {

        double mouseX = context.pointerX();
        double mouseY = context.pointerY();
        int button = context.button();
        if (!isVisible() || !isEnabled() || button != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
            return false;
        }
        if (view.status().error() != null && statusRect.contains(mouseX, mouseY) && onRetry != null) {
            onRetry.run();
            return true;
        }
        if (searchRect.contains(mouseX, mouseY)) {
            searchActive = true;
            focusState().focusWithin(search);
            if (search.mousePressed(context)) {
                return true;
            }
        }
        if (policy != null && policy.scoped() && scopeRect.contains(mouseX, mouseY)) {

            listener.onScopeChanged(nextScope(view.navigation().scope()));
            scroll.setOffset(0);
            cursor = -1;
            hoveredIndex = -1;
            return true;
        }
        // 滚动条：点轨道即跳到该处，按住不放继续拖
        if (scroll.mousePressed(context)) {
            searchActive = false;
            search.focusState().clear();
            return true;
        }
        if (canClear() && clearRect.contains(mouseX, mouseY)) {
            listener.onSelectionChanged(List.of());
            return true;
        }
        if (canPrev() && prevRect.contains(mouseX, mouseY)) {
            searchActive = false;
            search.focusState().clear();
            listener.onPageChange(-1);
            return true;
        }
        if (canNext() && nextRect.contains(mouseX, mouseY)) {
            searchActive = false;
            search.focusState().clear();
            listener.onPageChange(1);
            return true;
        }
        int hit = context.hit() == null ? cellIndexAt(mouseX, mouseY) : context.hit().rowIndex(this);
        if (hit >= 0) {
            searchActive = false;
            search.focusState().clear();
            cursor = hit;
            toggle(entries().get(hit).id());
            return true;
        }
        return bounds().contains(mouseX, mouseY);
    }

    @Override
    public boolean mouseReleased(UiInputContext context) {
        return scroll.mouseReleased(context) || search.mouseReleased(context);
    }

    @Override
    public boolean mouseDragged(UiInputContext context, double dragX, double dragY) {
        return scroll.mouseDragged(context, dragX, dragY)
                || search.isFocused() && search.mouseDragged(context, dragX, dragY);
    }

    /** 只在滚动目标改变时消费，底页隔离由所在的模态层负责。 */
    @Override
    public boolean mouseScrolled(UiInputContext context, double scrollX, double scrollY) {
        return isEnabled() && coversWheel(context.pointerX(), context.pointerY())
                && scroll.scrollByPixels(scrollY * scroll.step());
    }

    /** {@inheritDoc} */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (!isVisible() || !isEnabled() || !isFocused()) {
            return false;
        }
        if (searchActive) {
            if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
                searchActive = false;
                search.focusState().clear();
                search.clear();
                listener.onSearch("");
                return true;
            }
            return search.keyPressed(keyCode, scanCode, modifiers);
        }
        switch (keyCode) {
            case GLFW.GLFW_KEY_LEFT -> moveCursor(-1);
            case GLFW.GLFW_KEY_RIGHT -> moveCursor(1);
            case GLFW.GLFW_KEY_UP -> moveCursor(-columns());
            case GLFW.GLFW_KEY_DOWN -> moveCursor(columns());
            case GLFW.GLFW_KEY_HOME -> setCursor(0);
            case GLFW.GLFW_KEY_END -> setCursor(entries().size() - 1);
            case GLFW.GLFW_KEY_PAGE_UP -> scrollRows(-visibleRows());
            case GLFW.GLFW_KEY_PAGE_DOWN -> scrollRows(visibleRows());
            case GLFW.GLFW_KEY_SPACE -> toggleCursor();
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> activateCursor();
            default -> {
                return false;
            }
        }
        return true;
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        return searchActive && search.keyReleased(keyCode, scanCode, modifiers);
    }

    /** {@inheritDoc} */
    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        if (!isVisible() || !isEnabled() || !isFocused()) {
            return false;
        }
        if (!searchActive) {
            searchActive = true;
            focusState().focusWithin(search);
            search.clear();
        }
        return search.charTyped(codePoint, modifiers);
    }

    private void moveCursor(int delta) {
        if (entries().isEmpty()) {
            return;
        }
        setCursor(Math.max(0, cursor) + delta);
    }

    private void setCursor(int index) {
        if (entries().isEmpty()) {
            cursor = -1;
            return;
        }
        cursor = Math.clamp(index, 0, entries().size() - 1);
        ensureCursorVisible();
    }

    // 翻页按钮之外的行级翻屏：列表比一页高，PageUp/PageDown 按可见行滚动
    private void scrollRows(int delta) {
        scroll.setOffset(scroll.offset() + delta * ROW_HEIGHT);
    }

    private void toggleCursor() {
        if (cursor < 0 || cursor >= entries().size()) {
            return;
        }
        toggle(entries().get(cursor).id());
    }

    private void activateCursor() {
        if (cursor < 0 || cursor >= entries().size()) {
            return;
        }
        String id = entries().get(cursor).id();
        if (unavailableReason.apply(id) != null) return;
        if (selectionMode == Mode.SINGLE && !selection().contains(id)) toggle(id);
        listener.onActivate(id);
        listener.onConfirm();
    }

    // 选择切换：单选模式替换旧选择，多选模式切换单项
    private void toggle(String id) {
        if (id == null || id.isBlank()) {
            return;
        }
        // 冲突项禁止新增，但保留取消已有冲突项的修复入口。
        if (!selection().contains(id) && unavailableReason.apply(id) != null) return;
        List<String> next = new ArrayList<>(selection());
        if (selectionMode == Mode.MULTIPLE) {
            if (!next.remove(id)) next.add(id);
        } else {
            next.clear();
            next.add(id);
        }
        listener.onSelectionChanged(List.copyOf(next));
    }

    /** {@inheritDoc} */
    @Override
    public boolean isFocused() {
        return focusState().containsFocus();
    }

    /** {@inheritDoc} */
    @Override
    public boolean activate() {
        if (!isEnabled() || cursor < 0 || cursor >= entries().size()) {
            return false;
        }
        activateCursor();
        return true;
    }

    @Override
    public Component accessibleName() {
        return Component.empty().append(texts.selection()).append(" " + selection().size() + "/" + entries().size());
    }

    // 悬停提示的每一行：条目只给显示名与注册名，宿主附加说明（标签成员、预览不可用）另起一行
    private List<Component> tooltipLines(int hit, double mouseX, double mouseY) {
        if (policy != null && policy.scoped() && scopeRect.contains(mouseX, mouseY)) {
            return List.of(scopeText(view.navigation().scope()));
        }
        if (isEnabled() && canPrev() && prevRect.contains(mouseX, mouseY)) {
            return List.of(texts.prevPage());
        }
        if (isEnabled() && canNext() && nextRect.contains(mouseX, mouseY)) {
            return List.of(texts.nextPage());
        }
        if (canClear() && clearRect.contains(mouseX, mouseY)) {
            return List.of(texts.clear());
        }
        if (hit < 0) {
            return List.of();
        }
        Entry entry = entries().get(hit);
        List<Component> lines = new ArrayList<>(3);
        lines.add(rowLabel(entry));
        lines.add(Component.literal(entry.id()));
        Component reason = unavailableReason.apply(entry.id());
        if (reason != null) lines.add(reason);
        Component suffix = tooltipSuffix.apply(entry.id());
        if (suffix != null) {
            lines.add(suffix);
        }
        return lines;
    }
    /** 使用当前布局解析实际命中，保留容器归属与叶子身份。 */
    @Override
    public @Nullable UiPointerHit hitTest(double x, double y) {
        if (!isVisible() || !isEnabled()) return null;
        UiPointerHit scrollbar = scroll.hitTest(x, y);
        if (scrollbar != null) return scrollbar.within(this);
        if (!bounds().contains(x, y)) return null;
        if (searchRect.contains(x, y)) {
            UiPointerHit hit = search.hitTest(x, y);
            if (hit != null) return hit.within(this).preservingFocus();
        }
        UiPointerHit hit = UiPointerHit.leaf(this, x, y);
        int index = cellIndexAt(x, y);
        if (index >= 0) {
            UiRect cell = scroll.toScreen(cellBounds.get(index));
            hit = hit.withRow(this, index, entries().get(index).id(), cell);
        }
        hit = hit.withTextTooltip(tooltipLines(index, x, y), bounds());
        return scopeRect.contains(x, y) ? hit.preservingFocus() : hit;
    }

}
