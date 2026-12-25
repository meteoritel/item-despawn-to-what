package com.meteorite.itemdespawntowhat.client.ui.widget;

import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * 数值控件与精确文本的双向绑定：统一预览、提交、取消与程序回填的重入保护。
 *
 * <p>供宿主自定义区间条（{@link AbstractBarShell}、{@link UiRangeBar}、{@link UiCyclicTimeBar}）
 * 与复合表单（如气候控件）共用；解析返回 {@code null} 时保留当前输入原文，数值停在最近有效位置。</p>
 *
 * @param <V> 不可变数值快照类型
 * @param <T> 不可变文本快照类型
 */
public final class ValueTextBinding<V, T> {

    private final Supplier<V> readValue;
    private final Predicate<@NotNull V> writeValue;
    private final Supplier<T> readText;
    private final Consumer<T> writeText;
    private final Function<T, @Nullable V> parse;
    private final Function<V, T> format;
    private final Runnable committed;
    private boolean writingText;
    private boolean textPreviewing;
    private boolean valueChanging;
    private V textStartValue;
    private T textStartText;
    private T valueStartText;
    private T previousText;

    /**
     * 注入控件读写与文本转换；构造时仅读取初始快照，不写控件或发出提交事件。
     *
     * @param readValue  读取当前数值
     * @param writeValue 精确回填数值，返回是否接受
     * @param readText   读取当前文本快照
     * @param writeText  回填文本，不应产生文本编辑历史
     * @param parse      解析文本，非法或未完成输入返回 {@code null}
     * @param format     将数值转换为显示文本
     * @param committed  一次用户提交的宿主通知
     */
    public ValueTextBinding(Supplier<V> readValue, Predicate<@NotNull V> writeValue,
                            Supplier<T> readText, Consumer<T> writeText,
                            Function<T, @Nullable V> parse, Function<V, T> format,
                            Runnable committed) {
        this.readValue = Objects.requireNonNull(readValue, "readValue");
        this.writeValue = Objects.requireNonNull(writeValue, "writeValue");
        this.readText = Objects.requireNonNull(readText, "readText");
        this.writeText = Objects.requireNonNull(writeText, "writeText");
        this.parse = Objects.requireNonNull(parse, "parse");
        this.format = Objects.requireNonNull(format, "format");
        this.committed = Objects.requireNonNull(committed, "committed");
        this.textStartValue = readValue.get();
        this.previousText = readText.get();
        this.textStartText = previousText;
        this.valueStartText = previousText;
    }

    /** 程序回填文本并刷新文本基线；回填期间忽略文本预览回调。 */
    public void setText(T text) {
        boolean previousWriting = writingText;
        writingText = true;
        try {
            writeText.accept(text);
            previousText = readText.get();
        } finally {
            writingText = previousWriting;
        }
    }

    /** 接受当前缓冲作为新的回退基线，不发出提交事件。 */
    public void acceptText() {
        textPreviewing = false;
        valueChanging = false;
        previousText = readText.get();
    }

    /** 预览当前文本；首次编辑记录回退起点，非法输入保留最近有效数值。 */
    public boolean previewText() {
        if (writingText) return true;
        if (!textPreviewing) {
            textStartValue = readValue.get();
            textStartText = previousText;
            textPreviewing = true;
        }
        T text = readText.get();
        V value = parse.apply(text);
        boolean accepted = value != null && writeValue.test(value);
        previousText = text;
        return accepted;
    }

    /** 提交精确文本；成功后规范化显示并通知宿主一次，失败保留当前缓冲。 */
    public boolean commitText(T text) {
        V value = parse.apply(text);
        if (value == null || !writeValue.test(value)) return false;
        acceptText();
        setText(format.apply(readValue.get()));
        committed.run();
        return true;
    }

    /** 完成文本编辑；非法缓冲保留原文并回退本次数值预览。 */
    public boolean finishText() {
        if (!textPreviewing) return true;
        if (commitText(readText.get())) return true;
        rollbackTextPreview();
        return false;
    }

    /** 保留输入原文，仅撤销尚未提交的数值预览。 */
    public void rollbackTextPreview() {
        if (!textPreviewing) return;
        V restored = textStartValue;
        acceptText();
        writeValue.test(restored);
    }

    /** 取消文本预览并恢复编辑前的数值与原始文本。 */
    public void cancelText() {
        if (textPreviewing) {
            V restoredValue = textStartValue;
            T restoredText = textStartText;
            acceptText();
            writeValue.test(restoredValue);
            setText(restoredText);
        }
    }

    /** 滑条开始操作时保存原始文本并结清先前文本预览。 */
    public void beginValueChange() {
        acceptText();
        valueStartText = readText.get();
        valueChanging = true;
    }

    /** 滑条预览只同步显示文本，不通知宿主提交。 */
    public void previewValue() {
        setText(format.apply(readValue.get()));
    }

    /** 滑条提交时同步显示文本并通知宿主一次。 */
    public void commitValue() {
        acceptText();
        previewValue();
        committed.run();
    }

    /** 滑条取消恢复数值后同步恢复操作前的原始文本。 */
    public void cancelValue() {
        if (!valueChanging) return;
        T restoredText = valueStartText;
        acceptText();
        setText(restoredText);
    }

    /** 滑条无净变化结束时恢复原始文本；已提交或取消时为空操作。 */
    public void finishValueChange() {
        cancelValue();
    }
}
