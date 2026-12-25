package com.meteorite.itemdespawntowhat.client.ui.screen.form;

import com.meteorite.itemdespawntowhat.client.edit.FieldPath;
import com.meteorite.meteosuikit.api.control.UiScrollView;
import com.meteorite.meteosuikit.api.input.UiChildren;
import com.meteorite.meteosuikit.api.input.UiInputTarget;
import org.lwjgl.glfw.GLFW;

import com.meteorite.meteosuikit.api.input.UiPointerHit;
import com.meteorite.meteosuikit.api.input.UiPointer;
import com.meteorite.meteosuikit.api.input.UiInputContext;
import com.meteorite.itemdespawntowhat.core.api.TaggedId;
import com.meteorite.itemdespawntowhat.client.ui.shared.CatalogSelectionBinding;
import com.meteorite.itemdespawntowhat.client.ui.shared.CatalogSelectionBinding.Mode;
import com.meteorite.itemdespawntowhat.client.edit.EditSession;
import com.meteorite.itemdespawntowhat.client.edit.EditorField;
import com.meteorite.itemdespawntowhat.client.edit.FormIssue;
import com.meteorite.itemdespawntowhat.client.edit.RuleValue;
import com.meteorite.itemdespawntowhat.client.edit.RuleDraft;
import com.meteorite.itemdespawntowhat.client.edit.TypeEditorDescriptor;
import com.meteorite.itemdespawntowhat.client.edit.TypeLabels;
import com.meteorite.meteosuikit.api.text.TextScroll;
import com.meteorite.meteosuikit.api.input.UiFocusTarget;
import com.meteorite.meteosuikit.api.input.UiInteractionSession;
import com.meteorite.meteosuikit.api.layout.UiLayoutNode;
import com.meteorite.meteosuikit.api.layout.UiLayoutSource;
import com.meteorite.meteosuikit.api.geometry.UiRect;
import com.meteorite.meteosuikit.api.render.UiRenderLayers;
import com.meteorite.itemdespawntowhat.client.ui.shared.FieldCatalogTypes;
import com.meteorite.itemdespawntowhat.client.ui.theme.UiHostTheme;
import com.meteorite.itemdespawntowhat.client.ui.theme.UiHostThemes;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Supplier;
import java.util.function.Predicate;
import java.util.function.Function;

import com.meteorite.itemdespawntowhat.client.ui.widget.UiButton;
import com.meteorite.itemdespawntowhat.client.ui.widget.UiButtonVariant;
import com.meteorite.meteosuikit.api.control.UiWidget;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/**
 * 描述符驱动的表单视图：把 TypeEditorDescriptor 的字段列表渲染成可滚动的一列控件。
 * <p>所有写入都经由 EditSession（统一撤销门面）落到 RuleDraft，控件本身不直接改草稿；
 * 界面不出现任何可编辑的 JSON 文本框，未识别字段原样保留。
 */
public final class FormView implements UiWidget, UiLayoutSource {

    // 宿主默认主题：屏幕从主题入口取样式后注入本类装配的控件
    private final UiHostTheme THEME;

    // 行间距
    private static final int ROW_GAP = 2;
    // 滚动条宽度
    private static final int SCROLLBAR_WIDTH = 4;

    // 定位高亮持续帧数（约 3 秒）
    private static final int HIGHLIGHT_TICKS = 60;

    private final Font font;
    final EditSession session;
    // 草稿装载与回写集中在 FormCommit
    private final FormCommit commit = new FormCommit(this);
    private static final int SCROLL_STEP = 24;
    private final UiChildren<FormRowInput> rowInputs = new UiChildren<>();
    FieldPath basePath;
    long loadedRevision;
    @Nullable RuleValue acceptedObject;
    final List<FormRow> rows = new ArrayList<>();
    private @Nullable SelectionCatalogOpener catalogOpener;
    private final Map<String, FormField> fields = new HashMap<>();
    private final List<FormField> fieldHandles = new ArrayList<>();

    /**
     * 字段目录入口由页面提供，表单传递确切字段路径与当前选择，不访问网络。
     */
    @FunctionalInterface
    public interface SelectionCatalogOpener {
        /**
         * 打开目录，确认后返回完整选择快照。
         *
         * @param field    字段描述符
         * @param path     字段在草稿中的确切路径
         * @param tags     是否只浏览标签
         * @param filter   资源条目过滤条件，标签资格继续由字段声明决定
         * @param binding  接收端声明的模式、初始快照与确认出口
         */
        void open(EditorField field, FieldPath path, boolean tags, @Nullable Predicate<String> filter,
                  CatalogSelectionBinding binding);
    }

    /**
     * 设置返回完整选择快照的目录入口。
     *
     * @param opener 目录入口，null 表示移除入口
     */
    public void setSelectionCatalogOpener(@Nullable SelectionCatalogOpener opener) {
        catalogOpener = opener;
        for (FormRow row : rows) {
            row.pickers.clear();
            addPickers(row);
        }
    }

    private @Nullable ConditionEditingSupport conditionEditingSupport;
    private @Nullable Function<FormView, ConditionEditContextFactory> conditionContextFactory;
    private @Nullable Runnable changeListener;
    private final List<FieldWritten> fieldWrites = new ArrayList<>();
    private final List<Consumer<FieldPath>> fieldCommits = new ArrayList<>();
    private @Nullable Function<RuleValue, Consumer<RuleDraft>> relatedEdit;
    private @Nullable DefaultValues defaultValues;
    private @Nullable String undoOperation;

    /** 同次历史中的关联字段写入；只允许同步使用本次草稿。 */
    @FunctionalInterface
    public interface FieldWritten {
        /** 字段已写入本次草稿；before 是该字段写入前的独立值。 */
        void written(RuleDraft draft, FieldPath path, @Nullable RuleValue before);
    }

    /** 宿主提供的缺省显示值，不改变字段的省略状态。 */
    @FunctionalInterface
    public interface DefaultValues {
        /** 按当前表单路径和所在对象计算字段的有效缺省值。 */
        @Nullable RuleValue value(FieldPath basePath, RuleValue owner, EditorField field);
    }

    /** 按注册顺序组合同次历史中的业务关联写入。 */
    public void addFieldWritten(FieldWritten listener) { fieldWrites.add(listener); }

    /** 字段接受完成后同步局部视图；回调不参与草稿事务。 */
    public void addFieldCommitted(Consumer<FieldPath> listener) { fieldCommits.add(listener); }

    /** 写入前捕获关联更新所需的旧状态，在本次字段写入后应用返回的动作。 */
    public void setRelatedEdit(@Nullable Function<RuleValue, Consumer<RuleDraft>> edit) { relatedEdit = edit; }

    /** 注入宿主有效默认值；独立表单默认使用字段声明。 */
    public void setDefaultValues(@Nullable DefaultValues values) { defaultValues = values; }

    /** 指定本表单字段的撤销标签；未指定时由字段控件表达。 */
    public void setUndoOperation(@Nullable String operation) { undoOperation = operation; }

    @Nullable RuleValue defaultValue(FormRow row, RuleValue owner) {
        if (row.defaultValue != null) return row.defaultValue.get();
        RuleValue effective = defaultValues == null ? null : defaultValues.value(basePath, owner, row.field);
        return effective == null ? row.field.defaultValue() : effective;
    }

    @Nullable Consumer<RuleDraft> relatedEdit() {
        return relatedEdit == null ? null : relatedEdit.apply(session.root());
    }

    String undoOperation(FormRow row) {
        if (undoOperation != null) return undoOperation;
        return parent == null ? row.control.undoOpKey() : parent.undoOperation(row);
    }

    void notifyFieldCommitted(FieldPath path) {
        for (Consumer<FieldPath> listener : fieldCommits) listener.accept(path);
        refreshRowVisibility();
        if (parent != null) parent.notifyFieldCommitted(path);
    }

    // 输入被上限拒绝时的即时提示出口（页面显示 notice）
    private @Nullable Consumer<Component> rejectedNoticeHandler;
    // 本次按下命中的控件：释放与拖动只派发给它，避免无关控件吞掉释放或残留按下态

    private int labelWidth = 88;
    private int rowGap = ROW_GAP;
    private int minimumControlHeight;
    private boolean catalogSelections;
    private int viewportX;
    private int viewportY;
    private int viewportWidth;
    int viewportHeight;
    final UiScrollView scroll = new UiScrollView();
    private int contentHeight;
    boolean visible = true;
    boolean enabled = true;
    // 子列表里的子表单：只由自己的渲染帧驱动，顶层表单由页面 tick 统一驱动
    private boolean childForm;
    @Nullable FormView parent;
    private @Nullable FieldPath highlightPath;
    private int highlightTicks;
    // 行几何测量缓存：只有宽度、行结构、可见性或控件高度等真实几何输入变化后重算，
    // 静止帧与滚动帧直接复用上一次测量结果，避免把测量绑到帧循环上。
    private boolean measureDirty = true;
    private int measuredWidth = -1;
    private int measuredContentHeight;
    // 屏幕同步缓存：内容原点未变且测量未失效时跳过整表 setBounds，静止帧零逐行同步开销。
    private int syncedOriginX = Integer.MIN_VALUE;
    private int syncedOriginY = Integer.MIN_VALUE;
    // 几何变化出口：页面据此让自己的布局缓存失效，滚动帧因此不必重排页面。
    private @Nullable Runnable geometryListener;
    // 高亮框缓存：随同步一起重算，渲染帧不再分配矩形。
    private @Nullable UiRect highlightBounds;

    /**
     * 独立表单入口使用默认主题。
     */
    public FormView(Font font, EditSession session, FieldPath basePath) {
        this(UiHostThemes.defaultTheme(), font, session, basePath);
    }

    /**
     * 页面装配时显式注入主题，子表单和字段继承同一实例。
     */
    public FormView(UiHostTheme theme, Font font, EditSession session, FieldPath basePath) {
        this.THEME = UiHostThemes.require(theme);
        this.font = font;
        this.session = session;
        this.basePath = basePath;
    }

    /**
     * 当前表单及其字段使用的主题。
     */
    public UiHostTheme theme() {
        return THEME;
    }

    /**
     * 用描述符整体替换字段列表
     */
    public List<FormField> setDescriptor(TypeEditorDescriptor descriptor) {
        unmount();
        rows.clear();
        rowInputs.clear();
        focusRevision++;
        fields.clear();
        fieldHandles.clear();
        List<FormField> handles = new ArrayList<>();
        for (EditorField field : descriptor.fields()) {
            handles.add(addField(field));
        }
        return List.copyOf(handles);
    }

    /**
     * 追加一个字段
     */
    public FormField addField(EditorField field) {
        var catalogType = FieldCatalogTypes.catalogTypeOf(field);
        boolean iconSelection = catalogSelections && catalogType != null && field.isCatalogReference();
        FormRow row = new FormRow(field, pathFor(field), iconSelection
                ? new CatalogSelectionControl(THEME, font, field, this::notifyChanged)
                : FormControl.create(THEME, font, new FormControlContext(this), field, this::notifyChanged));
        row.control.setMinimumHeight(minimumControlHeight);
        // 控件自身高度变化（如条件树摘要行数）经这一出口让行测量与页面布局失效
        row.control.setOnGeometryChanged(this::invalidateMeasure);
        row.control.setRejectedNotice(message -> {
            if (rejectedNoticeHandler != null) {
                rejectedNoticeHandler.accept(message);
            }
        });
        FormField handle = new FormField(this, row);
        if (fields.containsKey(field.name()) && !field.isDisplayOnly()) {
            throw new IllegalArgumentException("Duplicate form field: " + field.name());
        }
        fields.putIfAbsent(field.name(), handle);
        fieldHandles.add(handle);
        addPickers(row);
        rows.add(row);
        rowInputs.add(row.input);
        invalidateMeasure();
        return handle;
    }

    // 所有关联写同步使用同一草稿；控件刷新留到提交完成后。
    void notifyFieldWritten(RuleDraft draft, FieldPath path, @Nullable RuleValue before) {
        for (FieldWritten listener : fieldWrites) listener.written(draft, path, before);
        if (parent != null) parent.notifyFieldWritten(draft, path, before);
    }

    /**
     * 装配时取得必需字段；描述符不匹配时立即报告，而非忽略行配置。
     */
    public FormField field(String name) {
        FormField field = fields.get(name);
        if (field == null) throw new IllegalArgumentException("Missing form field: " + name + " in " + basePath);
        return field;
    }


    /**
     * 描述符字段的有序句柄，用于按字段元数据装配。
     */
    public List<FormField> fields() {
        return List.copyOf(fieldHandles);
    }

    void setRowVisible(FormRow row, boolean visible) {
        if (row.visible == visible) return;
        row.visible = visible;
        focusRevision++;
        if (!visible) {
            row.control.endInteractions(UiInteractionSession.EndReason.HIDDEN);
            List<UiFocusTarget> targets = new ArrayList<>();
            row.control.addFocusTargets(targets::add);
            targets.forEach(target -> target.focusState().clear());
        }
        invalidateMeasure();
    }

    void refreshRowVisibility() {
        boolean changed = false;
        for (FormRow row : rows)
            if (row.visibility != null) {
                boolean next = row.visibility.getAsBoolean();
                if (row.visible != next) {
                    setRowVisible(row, next);
                    row.wasEditing = false;
                    changed = true;
                }
            }
        if (changed) {
            invalidateMeasure();
            layout(viewportX, viewportY, viewportWidth, viewportHeight);
        }
    }

    /**
     * 卡片编辑页与条件树参数框启用，弹窗等其它宿主保留原有密度。
     */
    public void useCardSpacing() {
        minimumControlHeight = FormControl.CARD_CONTROL_HEIGHT;
        rowGap = 6;
        for (FormRow row : rows) row.control.setMinimumHeight(minimumControlHeight);
        invalidateMeasure();
    }

    /**
     * 在装配字段之前启用；输入页统一使用目录添加物品和标签。
     */
    public void useCatalogSelections() {
        catalogSelections = true;
    }

    /**
     * 基本页以紧凑密度显示，不重复给可选值添加默认前缀。
     */
    public void useCompactSpacing() {
        minimumControlHeight = 18;
        rowGap = 4;
        labelWidth = 64;
        for (FormRow row : rows) row.control.setMinimumHeight(minimumControlHeight);
        invalidateMeasure();
    }

    /**
     * 输入被上限拒绝时的即时提示出口
     */
    public void setOnRejectedNotice(@Nullable Consumer<Component> handler) {
        this.rejectedNoticeHandler = handler;
    }

    // 支持叶子面板在描述符载入后挂接目录入口。
    private void addPickers(FormRow row) {
        if (catalogOpener != null && FieldCatalogTypes.catalogTypeOf(row.field) != null
                && row.field.isCatalogReference()) {
            row.pickers.add(new UiButton(THEME, font,
                    Component.translatable(TypeLabels.UI_PREFIX + "pick." + (catalogSelections ? "add" : "open")),
                    UiButtonVariant.SECONDARY, () -> pick(row, false)).setChipStyle(true));
            if (!catalogSelections && row.field.allowsTags()) row.pickers.add(
                    new UiButton(THEME, font,
                            Component.translatable(TypeLabels.UI_PREFIX + "pick.tags"),
                            UiButtonVariant.SECONDARY, () -> pick(row, true)).setChipStyle(true));
        }
        row.refreshButtons();
    }

    private void pick(FormRow row, boolean tags) {
        openCatalog(row, row.field, () -> row.path, tags, () -> {
            RuleValue existing = session.valueAt(row.path);
            Mode mode = row.field.isMultiCatalog() ? Mode.MULTIPLE : Mode.SINGLE;
            List<String> initial = references(row.field, existing);
            return new CatalogSelectionBinding(mode, initial, ids -> {
                // 协调可编辑引用时保留其它原始元素及保留项的顺序。
                RuleValue value;
                if (mode == Mode.MULTIPLE) {
                    RuleValue.Sequence array = RuleValue.list();
                    var chosen = Set.copyOf(ids);
                    LinkedHashSet<String> remaining = new LinkedHashSet<>(ids);
                    if (existing != null && existing.isList()) for (RuleValue element : existing.items()) {
                        if (!selectable(row.field, element) || chosen.contains(element.asText())) {
                            array.add(element.deepCopy());
                            if (element.isText()) remaining.remove(element.asText());
                        }
                    }
                    remaining.forEach(id -> array.add(RuleValue.text(id)));
                    value = array.build();
                } else {
                    value = ids.isEmpty() ? null : RuleValue.text(ids.getFirst());
                }
                writeField(row, value);
                reloadField(row);
                notifyChanged();
            });
        });
    }

    // 选择集只消费当前字段可编辑的引用，原始值协调时保留其它数据。
    private static boolean selectable(EditorField field, RuleValue value) {
        if (!value.isText()) return false;
        TaggedId reference = TaggedId.tryParse(value.asText());
        return reference != null && (!reference.tag() || field.allowsTags());
    }

    private static List<String> references(EditorField field, @Nullable RuleValue value) {
        if (value == null) return List.of();
        if (field.isMultiCatalog() && value.isList()) {
            return value.items().stream().filter(element -> selectable(field, element)).map(RuleValue::asText).toList();
        }
        return selectable(field, value) ? List.of(value.asText()) : List.of();
    }

    // 复合控件按本次操作声明模式；路径和初始值在待提交输入完成后读取。
    void openReferenceChoice(FormControl control, EditorField field, Supplier<FieldPath> path, Mode mode,
                             Supplier<List<String>> selected, Consumer<List<String>> onPicked) {
        FormRow row = rows.stream().filter(candidate -> candidate.control == control).findFirst().orElseThrow();
        openCatalog(row, field, path, false, () -> new CatalogSelectionBinding(mode, selected.get(), onPicked));
    }

    // 行级与复合控件共用本次打开的固定修订和所属行，表单刷新无法使旧回调重新生效。
    private void openCatalog(FormRow row, EditorField field, Supplier<FieldPath> targetPath, boolean tags,
                             Supplier<CatalogSelectionBinding> receiver) {
        if (!enabled || !row.visible || !row.attached || catalogOpener == null) return;
        commitPendingInputs();
        if (!enabled || !row.visible || !row.attached) return;
        long revision = session.revision();
        FieldPath ownerPath = row.path;
        FieldPath path = targetPath.get();
        if (path == null) {
            rejectSelection();
            return;
        }
        CatalogSelectionBinding target = receiver.get();
        CatalogSelectionBinding guarded = new CatalogSelectionBinding(target.mode(), target.initialSelection(), ids -> {
            if (!enabled || !row.visible || !row.attached || !ownerPath.equals(row.path) || revision != session.revision()
                    || !path.equals(targetPath.get())) {
                rejectSelection();
                return;
            }
            if (!ids.equals(target.initialSelection())) target.confirm(ids);
        });
        catalogOpener.open(field, path, tags, row.catalogFilter, guarded);
    }

    private void rejectSelection() {
        if (rejectedNoticeHandler != null) rejectedNoticeHandler.accept(
                Component.translatable(TypeLabels.UI_PREFIX + "pick.target_changed"));
    }

    // 字段在草稿中的路径：原始 JSON 行与说明行指向所在对象本身
    private FieldPath pathFor(EditorField field) {
        if (field.isDisplayOnly()) {
            return basePath;
        }
        return childPath(FieldPath.key(field.name()));
    }

    void changeChildStructure(String relative, Runnable change, Supplier<RuleValue> value) {
        commit.changeStructure(relative, change, value);
    }

    void clearChildInputs(FieldPath relative) {
        session.clearPendingInputs(childPath(relative));
    }

    // 重排嵌套表单时同步输入路径，不把下标变化绑定到另一个子项。
    void rebase(FieldPath nextBase) {
        retainPendingInputs();
        session.remapPendingInputs(basePath, nextBase);
        basePath = nextBase;
        for (FormRow row : rows) row.path = pathFor(row.field);
    }

    // 拼接子路径
    FieldPath childPath(FieldPath relative) {
        return basePath.append(relative);
    }

    /**
     * 装配条件编辑的共享定义能力（类型清单、按场景创建、解码注册表）。
     *
     * @param support 共享定义能力，null 时条件树控件只读回退
     */
    public void setConditionEditingSupport(@Nullable ConditionEditingSupport support) {
        this.conditionEditingSupport = support;
    }

    /**
     * 按实际宿主表单绑定条件上下文工厂；嵌套表单继承配方并使用自身身份。
     *
     * @param factory 上下文工厂，null 时不提供条件画布入口
     */
    public void setConditionContextFactory(@Nullable Function<FormView, ConditionEditContextFactory> factory) {
        this.conditionContextFactory = factory;
    }

    // 条件树控件所用的共享定义能力（可为空，为空时条件字段只读回退）
    @Nullable ConditionEditingSupport conditionEditingSupport() {
        return conditionEditingSupport;
    }

    // 为实际条件字段创建局部上下文：字段路径取自与本行相同的 pathFor，所属对象由本表单基路径显式给出
    @Nullable ConditionEditContext conditionContext(EditorField field) {
        if (conditionContextFactory == null) return null;
        return conditionContextFactory.apply(this).create(pathFor(field), basePath);
    }

    public void setLabelWidth(int width) {
        this.labelWidth = Math.max(0, width);
        invalidateMeasure();
    }

    /**
     * 指定可用宽度下解析出的统一标签列宽。
     * <p>卡片外的行（例如产物档位）要和表单控件列左右对齐，必须读同一份解析结果，
     * 各自按固定像素推算会随可用宽度产生偏差。窄宽度返回 0，表示标签叠到控件上方。
     *
     * @param availableWidth 表单可用宽度
     * @return 标签列宽
     */
    public int labelColumnWidth(int availableWidth) {
        return FormRowLayout.labelColumnWidth(availableWidth, labelWidth, minimumControlHeight, rowGap, THEME);
    }

    /**
     * 标签列与控件之间的统一留白，与 {@link #labelColumnWidth(int)} 配套使用。
     *
     * @return 留白像素
     */
    public int labelGap() {
        return FormRowLayout.labelGap();
    }

    /**
     * 卡片密度下表单行的实际行高。
     * <p>卡片外的行按同一高度摆放，上下缘才能与表单行对齐。
     *
     * @return 行高像素
     */
    public int rowControlHeight() {
        return Math.max(THEME.rowHeight(), minimumControlHeight);
    }

    /**
     * 相邻表单行之间的间距，与 {@link #rowControlHeight()} 配套使用。
     * <p>卡片外的行插在表单之前，间距取同一值，才能在纵向节奏上与表单行连成一体。
     *
     * @return 行间距像素
     */
    public int rowGap() {
        return rowGap;
    }

    public void setOnChanged(Runnable listener) {
        this.changeListener = listener;
    }

    // 完成的滑条、开关和选择操作立即写入；聚焦文本仍只保留缓冲。
    void notifyChanged() {
        invalidateMeasure();
        refreshRowVisibility();
        if (parent == null) applyToDraft();
        if (changeListener != null) {
            changeListener.run();
        }
    }

    // ---- 草稿写入薄封装：实现集中在 FormCommit ----

    public void reload() {
        commit.reload();
        invalidateMeasure();
        refreshRowVisibility();
        retainPendingInputs();
    }

    public void reloadWith(RuleValue object) {
        commit.reloadWith(object);
        invalidateMeasure();
        refreshRowVisibility();
        retainPendingInputs();
    }

    /**
     * 保存会话内输入，不改变规则 JSON 或配置历史。
     */
    public void retainPendingInputs() {
        commit.retainPendingInputs();
    }

    /**
     * 完成当前字段输入；只写合法值，非法文本留在会话缓冲。
     */
    public boolean commitPendingInputs() {
        return commit.commitPendingInputs();
    }

    /**
     * 把控件值写回草稿；逐字段比较，只有真正变化才记入撤销历史
     */
    public boolean applyToDraft() {
        return commit.applyToDraft();
    }

    void finishInputs() {
        for (FormRow row : List.copyOf(rows)) if (row.attached && row.visible) row.control.finishInput();
    }

    void reloadField(FormRow row) {
        commit.reloadField(row);
        invalidateMeasure();
        refreshRowVisibility();
    }

    // 输入分发桥接：字段提交与最近输入接受
    void acceptInput(FormRow row) {
        commit.acceptInput(row);
    }

    void writeField(FormRow row, @Nullable RuleValue next) {
        commit.writeField(row, next);
    }

    // 布局/滚动薄封装：状态在本类，几何计算集中在 FormRowLayout

    private int layoutRows(int availableWidth) {
        return FormRowLayout.layoutRows(rows, availableWidth, labelWidth, rowGap, minimumControlHeight, font, THEME);
    }

    /**
     * 登记几何变化回调：行高、可见性、按钮等变化后通知页面让布局缓存失效。
     *
     * @param listener 回调；null 表示取消登记
     */
    public void setOnGeometryChanged(@Nullable Runnable listener) {
        this.geometryListener = listener;
    }

    /**
     * 行几何是否有待重测：页面据此决定是否需要重新布局。
     */
    public boolean needsMeasure() {
        return measureDirty || themeRevision != THEME.revision();
    }

    /**
     * 标记行几何失效：下一次测量前不复用缓存，并通知页面重新布局。
     *
     * <p>所有可能改变行高度或按钮排布的入口都必须经过这里，页面布局因此只需要在真实几何
     * 变化时执行一次，而不是每帧重排。</p>
     */
    void invalidateMeasure() {
        measureDirty = true;
        syncedOriginX = Integer.MIN_VALUE;
        syncedOriginY = Integer.MIN_VALUE;
        if (geometryListener != null) {
            geometryListener.run();
        }
    }

    // 按宽度测量行几何：几何输入与宽度都没变时复用缓存
    private long themeRevision = -1;

    private int measureRows(int availableWidth) {
        if (themeRevision != THEME.revision()) {
            themeRevision = THEME.revision();
            invalidateMeasure();
        }
        int width = Math.max(0, availableWidth);
        if (!measureDirty && measuredWidth == width) {
            return measuredContentHeight;
        }
        measuredWidth = width;
        measuredContentHeight = layoutRows(width);
        measureDirty = false;
        // 测量重写了行几何，强制下一次同步重新落屏
        syncedOriginX = Integer.MIN_VALUE;
        syncedOriginY = Integer.MIN_VALUE;
        return measuredContentHeight;
    }

    /**
     * 视口竖直平移：页面滚动时只改视口原点，行几何与按钮内容坐标保持不变。
     *
     * <p>同步阶段只把行原点平移到位，不重新测量文本宽度；页面滚动因此不再触发整页重排。</p>
     *
     * @param deltaY 屏幕坐标增量（正数向下）
     */
    public void shiftViewportY(int deltaY) {
        if (deltaY == 0) return;
        viewportY += deltaY;
        updateScrollGeometry();
    }

    /**
     * 把行几何同步到屏幕：只叠加内容原点与滚动偏移。
     *
     * <p>原点与测量都没变时直接返回，因此静止帧不做任何逐行 setBounds。</p>
     */
    void syncBounds() {
        int originX = viewportX;
        int originY = viewportY - scroll.offset();
        if (!measureDirty && originX == syncedOriginX && originY == syncedOriginY) {
            return;
        }
        FormRowLayout.syncBounds(rows, originX, originY);
        syncedOriginX = originX;
        syncedOriginY = originY;
        refreshHighlightBounds();
    }

    // 高亮框只在同步后重算一次，避免渲染帧每帧分配
    private void refreshHighlightBounds() {
        if (highlightTicks <= 0 || highlightPath == null) {
            highlightBounds = null;
            return;
        }
        for (FormRow row : rows) {
            if (!row.visible || !row.path.equals(highlightPath)) continue;
            highlightBounds = new UiRect(viewportX + row.controlRelX - 1,
                    rowScreenY(row) + row.controlRelY - 1,
                    row.controlWidth + 2, row.control.layoutHeight() + 2);
            return;
        }
        highlightBounds = null;
    }

    int maxScroll() {
        return scroll.maxOffset();
    }

    private int rowScreenY(FormRow row) {
        return FormRowLayout.rowScreenY(viewportY, row, scroll.offset());
    }

    boolean hasDraftChanges() {
        for (FormRow row : rows) {
            if (row.visible && !row.field.isDisplayOnly()
                    && row.control.issues(row.path).stream().noneMatch(FormIssue::blocking)
                    && !Objects.equals(row.control.originalValue(), row.control.draftValue())) return true;
        }
        return false;
    }

    FormView rootForm() { return parent == null ? this : parent.rootForm(); }

    // 组装当前控件的对象形态（子列表用）
    RuleValue draftObject() {
        RuleValue.Mapping object = RuleValue.mapping(acceptedObject);
        boolean changed = false;
        for (FormRow row : rows) {
            if (!row.visible || row.field.isDisplayOnly()) continue;
            RuleValue value = row.control.issues(row.path).stream().anyMatch(FormIssue::blocking)
                    ? row.control.originalValue() : row.control.draftValue();
            RuleValue original = acceptedObject == null ? null : acceptedObject.child(row.field.name());
            if (Objects.equals(original, value)) continue;
            changed = true;
            if (value == null) object.remove(row.field.name());
            else object.put(row.field.name(), value.deepCopy());
        }
        return !changed && acceptedObject != null ? acceptedObject.deepCopy() : object.build();
    }

    // 新建子表单（子列表的每一项）
    FormView newChildForm(FieldPath relativePath, List<EditorField> fields) {
        FormView child = new FormView(THEME, font, session, childPath(relativePath));
        child.childForm = true;
        child.parent = this;
        child.setOnGeometryChanged(this::invalidateMeasure);
        child.defaultValues = defaultValues;
        if (catalogSelections) child.useCatalogSelections();
        child.setConditionEditingSupport(conditionEditingSupport);
        child.setConditionContextFactory(conditionContextFactory);
        child.setSelectionCatalogOpener(catalogOpener);
        child.setLabelWidth(labelWidth);
        child.setOnChanged(this::notifyChanged);
        child.setOnRejectedNotice(rejectedNoticeHandler);
        for (EditorField field : fields) {
            child.addField(field);
        }
        return child;
    }

    /**
     * 本地校验问题清单
     */
    public List<FormIssue> issues() {
        List<FormIssue> list = new ArrayList<>();
        for (FormRow row : rows) {
            if (!row.visible || row.field.isNote()) {
                continue;
            }
            list.addAll(row.control.issues(row.path));
        }
        return list;
    }

    /**
     * 定位到指定草稿路径的字段：滚动使其整行可见、短暂高亮，返回其首个可聚焦目标（没有则返回 null）
     */
    public @Nullable UiFocusTarget revealPath(FieldPath path) {
        FormRow row = rowFor(path);
        if (row == null || !row.visible) {
            return null;
        }
        // 条件树行是条件问题的唯一入口：先问控件能否精确落点。无法落点时直接结束，
        // 不滚动、不高亮，也不退回到本行的打开按钮等通用焦点。
        // 普通控件保持原有顺序：先滚动高亮，再让控件处理嵌套定位
        boolean conditionEntry = row.control instanceof ConditionTreeControl;
        UiFocusTarget nestedTarget = null;
        if (conditionEntry) {
            nestedTarget = row.control.revealPath(path, row.path);
            if (nestedTarget == null) {
                return null;
            }
        }
        scroll.ensureVisible(new UiRect(0, row.contentY - 2, viewportWidth, row.contentHeight + 4));
        this.highlightPath = row.path;
        this.highlightTicks = HIGHLIGHT_TICKS;
        syncBounds();
        refreshHighlightBounds();
        if (!conditionEntry) {
            nestedTarget = row.control.revealPath(path, row.path);
        }
        if (nestedTarget != null && nestedTarget.canFocus()) return nestedTarget;
        List<UiFocusTarget> targets = new ArrayList<>();
        row.control.addFocusTargets(targets::add);
        for (UiFocusTarget target : targets) {
            if (target.canFocus()) {
                return target;
            }
        }
        return null;
    }

    // 按问题路径找行：路径可能正好是字段，也可能指向字段下的子项
    // 归属必须唯一：多行的字段段边界同时匹配同一路径说明描述符不唯一，此时拒绝定位，
    // 调用方在滚动、高亮与进入控件之前就会收到 null，不会先改动视图状态
    private @Nullable FormRow rowFor(FieldPath path) {
        if (path == null || path.isRoot()) {
            return null;
        }
        FormRow matched = null;
        for (FormRow row : rows) {
            if (row.field.isNote()) {
                continue;
            }
            if (path.isWithin(row.path)) {
                if (matched != null) {
                    return null;
                }
                matched = row;
            }
        }
        return matched;
    }

    private long focusRevision;

    @Override public long focusRevision() { return focusRevision + rowInputs.focusRevision() + UiWidget.super.focusRevision(); }

    /** 可见行沿成员结构贡献焦点。 */
    @Override
    public void addFocusTargets(Consumer<UiFocusTarget> out) {
        if (visible) rowInputs.addFocusTargets(out);
    }

    /** 推进表单内部及子控件的阻尼滚动，并在偏移更新时立即同步行控件几何。 */
    @Override
    public void advanceFrame(long nowMillis) {
        if (!visible) return;
        int before = scroll.offset();
        scroll.advanceFrame(nowMillis);
        if (scroll.offset() != before) {
            syncBounds();
        }
        rowInputs.advanceFrame(nowMillis);
    }

    /** 会话结束后传播子树的本地退出通知。 */
    @Override
    public void scopeExited(UiInteractionSession.EndReason reason) {
        scroll.scopeExited(reason);
        rowInputs.scopeExited(reason);
    }

    /**
     * 导出可见字段作用域与子控件，矩形复用排版后的屏幕坐标和实际视口。
     * 复合控件自行导出内部条目，其余控件沿焦点目标展开。
     */
    @Override
    public List<UiLayoutNode> layoutNodes() {
        if (!visible) {
            return List.of();
        }
        List<UiLayoutNode> nodes = new ArrayList<>();
        for (FormRow row : rows) {
            if (!row.visible) { continue; }
            List<UiLayoutNode> children = new ArrayList<>();
            if (row.control instanceof UiLayoutSource source) { children.addAll(source.layoutNodes()); }
            else {
                List<UiFocusTarget> targets = new ArrayList<>();
                row.control.addFocusTargets(targets::add);
                for (UiFocusTarget target : targets) {
                    if (target instanceof UiLayoutSource source) { children.addAll(source.layoutNodes()); }
                }
            }
            row.pickers.forEach(button -> children.addAll(button.layoutNodes()));
            row.actions.forEach(button -> children.addAll(button.layoutNodes()));
            int top = Math.max(viewportY, rowScreenY(row));
            int bottom = Math.min(viewportY + viewportHeight, rowScreenY(row) + row.contentHeight);
            if (bottom > top) {
                Component label = row.control.label();
                nodes.add(new UiLayoutNode(UiLayoutNode.Kind.FRAME,
                        new UiRect(viewportX, top, viewportWidth, bottom - top), label, font.width(label), viewportWidth,
                        true, true, List.copyOf(children)));
            }
        }
        return nodes;
    }

    /**
     * 每个字段独立完成编辑，切换到下一字段也提交一次，不按字符记录。
     */
    public void tick() {
        if (loadedRevision != session.revision()) reload();
        refreshRowVisibility();
        if (highlightTicks > 0) highlightTicks--;
        // 整表只保留一轮输入：本轮收尾的行由下方定点处理，不再重复扫描全表比较文本
        retainPendingInputs();
        for (FormRow row : rows) {
            if (!row.visible) continue;
            boolean editing = row.control.isEditing();
            if (row.wasEditing && !editing) {
                row.control.finishInput();
                if (!row.control.childForms().isEmpty() || row.control.issues(row.path).stream().noneMatch(FormIssue::blocking)) {
                    RuleValue next = row.control.draftValue();
                    writeField(row, next);
                } else {
                    // 收尾可能规范化文本缓冲：只对本次确实结束编辑的行定点重存，避免再扫全表
                    commit.retainRowInput(row);
                }
                // 收尾可能改变控件高度（列表/条件树的折叠展开等），让下一次布局重新测量
                invalidateMeasure();
            }
            row.wasEditing = editing;
        }
    }

    public boolean isEditing() {
        for (FormRow row : rows) {
            if (row.control.isEditing()) {
                return true;
            }
        }
        return false;
    }

    // 子表单布局：高度不限，返回内容高度（子列表用）
    int layoutUnbounded(int x, int y, int width) {
        return layout(x, y, width, Integer.MAX_VALUE / 4);
    }

    /**
     * 页面按实际内容分配空间，避免固定空白与表单互相挤占。
     */
    public int preferredHeight(int width) {
        return measureRows(width);
    }

    /**
     * 布局：返回内容总高度
     */
    public int layout(int x, int y, int width, int height) {
        this.viewportX = x;
        this.viewportY = y;
        this.viewportWidth = Math.max(0, width);
        this.viewportHeight = Math.max(0, height);
        int used = measureRows(this.viewportWidth);
        if (used > this.viewportHeight && this.viewportWidth > SCROLLBAR_WIDTH * 2) {
            used = measureRows(this.viewportWidth - SCROLLBAR_WIDTH);
        }
        this.contentHeight = used;
        clampScroll();
        syncBounds();
        return contentHeight;
    }

    /**
     * 流式排布：按可用宽度测量一次后把视口高度贴合内容高度，供页面表单直接使用。
     *
     * <p>替代「先 preferredHeight 再 layout」的两次测量：页面一次调用即可拿全行几何与内容高度，
     * 且这类表单内不出现滚动条，滚动偏移归零。</p>
     *
     * @param x     内容原点屏幕 X
     * @param y     内容原点屏幕 Y
     * @param width 可用宽度
     * @return 内容高度
     */
    public int layoutNatural(int x, int y, int width) {
        this.viewportX = x;
        this.viewportY = y;
        this.viewportWidth = Math.max(0, width);
        int used = measureRows(this.viewportWidth);
        this.viewportHeight = used;
        this.contentHeight = used;
        updateScrollGeometry();
        scroll.setOffset(0);
        syncBounds();
        return used;
    }

    private void clampScroll() {
        updateScrollGeometry();
    }

    private void updateScrollGeometry() {
        scroll.setViewport(viewportX, viewportY, viewportWidth, viewportHeight);
        scroll.setContentHeight(contentHeight);
        scroll.setScrollbarVisible(contentHeight > viewportHeight);
    }

    public int contentHeight() {
        return contentHeight;
    }

    @Override
    public UiRect bounds() {
        return new UiRect(viewportX, viewportY, viewportWidth, viewportHeight);
    }

    @Override
    public void setBounds(int x, int y, int width, int height) {
        layout(x, y, width, height);
    }

    @Override
    public boolean isVisible() {
        return visible;
    }

    public void setVisible(boolean newVisible) {
        this.visible = newVisible;
        if (!newVisible) {
            endInteractions(UiInteractionSession.EndReason.HIDDEN);
        }
    }

    public void setEnabled(boolean newEnabled) {
        this.enabled = newEnabled;
        if (!newEnabled) {
            endInteractions(UiInteractionSession.EndReason.DISABLED);
        }
        for (FormRow row : rows) {
            row.control.setEnabled(newEnabled);
            row.pickers.forEach(button -> button.setEnabled(newEnabled));
            row.actions.forEach(button -> button.setEnabled(newEnabled));
        }
    }


    /**
     * 表单从界面卸载
     */
    public void unmount() {
        endInteractions(UiInteractionSession.EndReason.UNMOUNTED);
        retainPendingInputs();
        for (FormRow row : rows) {
            for (FormView child : row.control.childForms()) child.unmount();
            row.attached = false;
        }
    }


    // 统一结束入口：把「未提交的预览」按原因回退或提交，交由各控件实现
    void endInteractions(UiInteractionSession.EndReason reason) {
        scroll.endInteraction(reason);
        for (FormRow row : rows) {
            row.control.endInteractions(reason);
        }
    }

    /** {@inheritDoc} */
    @Override
    public void render(GuiGraphics graphics, Font renderFont, UiPointer incomingPointer) {
        UiPointer pointer = incomingPointer.resolve(this).forTarget(this);
        if (!visible) {
            return;
        }
        // 顶层表单已由页面 tick 驱动，这里只补子列表里不在页面表单清单内的子表单；
        // 两处都调会让同一表单每帧 tick 两次（高亮衰减加倍、输入整理重复）
        if (childForm) tick();
        syncBounds();
        UiRenderLayers.enableScissor(graphics, new UiRect(viewportX, viewportY, viewportWidth, viewportHeight));
        try {
            for (FormRow row : rows) {
                if (!row.visible) continue;
                int screenY = rowScreenY(row);
                if (screenY + row.contentHeight < viewportY || screenY > viewportY + viewportHeight) {
                    continue;
                }
                if (row.field.isNote()) {
                    FormRowRenderer.drawNote(graphics, renderFont, row, screenY, viewportX, THEME);
                    continue;
                }
                if (row.labelShown) {
                    FormRowRenderer.drawLabel(graphics, renderFont, row, screenY, viewportX, minimumControlHeight, THEME);
                }
                if (row.control instanceof RawJsonControl raw) {
                    String summary = TextScroll.trimToWidth(renderFont, raw.summary(row.controlWidth), row.controlWidth, TextScroll.DEFAULT_ELLIPSIS);
                    graphics.drawString(renderFont, summary, viewportX + row.controlRelX, screenY + row.controlRelY,
                            THEME.palette().surfaces().text(), false);
                    continue;
                }
                for (UiInputTarget member : row.input.inputChildren()) {
                    if (member instanceof UiButton button) {
                        button.render(graphics, renderFont, pointer);
                    } else {
                        row.control.render(graphics, renderFont, pointer);
                        if (row.control.issues(row.path).stream().anyMatch(FormIssue::blocking)) {
                            int left = viewportX + row.controlRelX;
                            int top = screenY + row.controlRelY;
                            graphics.fill(left, top + row.control.layoutHeight() - 1,
                                    left + row.controlWidth, top + row.control.layoutHeight(), THEME.palette().controls().danger());
                        }
                    }
                }
            }
            if (highlightTicks > 0 && highlightBounds != null) {
                THEME.drawFocusOutline(graphics, highlightBounds);
            }
        } finally {
            UiRenderLayers.disableScissor(graphics);
        }
        if (scroll.isScrollbarVisible()) {
            scroll.renderScrollbar(graphics, THEME.themeSupplier());
        }
    }

    /** 滚动条优先，字段事件只进入已命中的行。 */
    @Override
    public boolean mousePressed(UiInputContext context) {
        if (!visible || !enabled || !bounds().contains(context.pointerX(), context.pointerY())) return false;
        syncBounds();
        boolean handled = context.hits(scroll) ? scroll.mousePressed(context) : rowInputs.mousePressed(context);
        if (handled) invalidateMeasure();
        return handled;
    }

    /** 未建立持续会话的配对释放仍沿原行派发。 */
    @Override
    public boolean mouseReleased(UiInputContext context) {
        return context.hits(scroll) ? scroll.mouseReleased(context) : rowInputs.mouseReleased(context);
    }

    /** 嵌套控件先消费滚轮，再由当前视口滚动。 */
    @Override
    public boolean mouseScrolled(UiInputContext context, double scrollX, double scrollY) {
        if (!visible || !bounds().contains(context.pointerX(), context.pointerY())) return false;
        if (rowInputs.mouseScrolled(context, scrollX, scrollY)) return true;
        return maxScroll() > 0 && scroll.scrollByPixels(scrollY * SCROLL_STEP);
    }

    /** 回调前固定行身份，重建后停止旧行提交。 */
    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        FormRow row = focusedFieldRow();
        if (rowInputs.keyPressed(keyCode, scanCode, modifiers)) {
            invalidateMeasure();
            if (row != null && row.attached) {
                retainPendingInputs();
                if (row.attached && (keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER)
                        && !row.field.isLongText()
                        && row.control.issues(row.path).stream().noneMatch(FormIssue::blocking)) {
                    writeField(row, row.control.draftValue());
                }
            }
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_PAGE_UP || keyCode == GLFW.GLFW_KEY_PAGE_DOWN) {
            scroll.setOffset(scroll.offset() + (keyCode == GLFW.GLFW_KEY_PAGE_UP ? -viewportHeight : viewportHeight));
            invalidateMeasure();
            return true;
        }
        return false;
    }

    /** 持续会话之外的按键释放沿持焦行派发。 */
    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        return rowInputs.keyReleased(keyCode, scanCode, modifiers);
    }

    /** 字符消费后保留该次输入所属行的待输入。 */
    @Override
    public boolean charTyped(char codePoint, int modifiers) {
        FormRow row = focusedFieldRow();
        if (!rowInputs.charTyped(codePoint, modifiers)) return false;
        if (row != null && row.attached) retainPendingInputs();
        return true;
    }

    private @Nullable FormRow focusedFieldRow() {
        for (FormRow row : rows) {
            if (row.attached && row.visible && row.control.hasFocus()) return row;
        }
        return null;
    }

    /** 使用当前布局解析实际命中，保留容器归属与叶子身份。 */
    @Override
    public @Nullable UiPointerHit hitTest(double x, double y) {
        if (!visible || !enabled || !bounds().contains(x, y)) return null;
        syncBounds();
        UiPointerHit scrollHit = scroll.hitTest(x, y);
        if (scrollHit != null) return scrollHit.within(this);
        for (int index = rows.size() - 1; index >= 0; index--) {
            FormRow row = rows.get(index);
            if (!row.attached || !row.visible) continue;
            UiPointerHit hit = row.input.hitTest(x, y);
            if (hit != null) return rowHit(row, index, hit);
            int screenY = rowScreenY(row);
            int labelHeight = row.narrow ? font.lineHeight : row.contentHeight;
            int labelWidth = row.field.isNote() || row.narrow ? row.controlWidth : row.labelWidth;
            if ((row.labelShown || row.field.isNote()) && x < viewportX + labelWidth
                    && y >= screenY && y < screenY + labelHeight)
                return rowHit(row, index, UiPointerHit.leaf(this, x, y).preservingFocus());
        }
        return null;
    }

    private UiPointerHit rowHit(FormRow row, int index, UiPointerHit hit) {
        UiRect rect = new UiRect(viewportX, rowScreenY(row), row.controlRelX + row.controlWidth, row.contentHeight);
        boolean childTooltip = hit.presentation() != null || hit.tooltip() != null && !hit.tooltip().tooltip().isEmpty();
        Component tip = FormRowRenderer.tooltip(row, font, childTooltip);
        if (tip != null) hit = hit.withPresentation(null).withTextTooltip(List.of(tip), rect);
        return hit.withRow(this, index, row.path, rect).within(this);
    }

}
