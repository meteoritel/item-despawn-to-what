package com.meteorite.itemdespawntowhat.client.ui.shared;

import com.meteorite.meteosuikit.api.render.UiIcon;
import java.util.Objects;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

/**
 * 悬停说明面板的一行语义内容：只描述「这一行是什么」与可选行首图标，不携带具体颜色。
 *
 * <p><b>职责</b>：把条件与动作的说明拆成可排版的语义行，由渲染方
 * （{@code client/ui/widget/UiDescriptionTooltip}）转换为 {@code UiRichTooltipSpec} 并按
 * {@link Kind} 排版、按 {@link Tone} 取主题色。条件画布、条件列表与效果列表因此共用同一套行模型。</p>
 *
 * @param kind   排版类型
 * @param tone   语义语气，渲染时映射为主题色
 * @param label  字段行左侧标签；非字段行为 {@code null}
 * @param text   行正文
 * @param indent 缩进层级，0 表示与面板文本左边距对齐
 * @param icon   可选行首图标
 */
public record DescriptionLine(Kind kind, Tone tone, @Nullable Component label, Component text, int indent,
                              @Nullable UiIcon icon) {

    /** 行的排版类型：决定缩进方式、字段标签、胶囊流分组与分隔线形态。 */
    public enum Kind {
        /** 普通文本行（可带行首图标）。 */
        TEXT,
        /** 标签 + 取值行（可带行首图标）。 */
        FIELD,
        /** 条目行：相邻同层级条目在富提示中自动聚合成流式标签胶囊。 */
        ENTRY,
        /** 分区标题。 */
        SECTION,
        /** 纯间距行。 */
        SPACER,
        /** 水平分隔线。 */
        DIVIDER
    }

    /** 行的语义语气：渲染时按主题色表映射，条件与动作只表达含义、不挑颜色。 */
    public enum Tone {
        TITLE,
        SECTION,
        VALUE,
        METRIC,
        REFERENCE,
        NOTE,
        DANGER,
        ALL,
        ANY,
        NOT
    }

    public DescriptionLine {
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(tone, "tone");
        Objects.requireNonNull(text, "text");
        if (kind == Kind.FIELD && label == null) {
            throw new IllegalArgumentException("字段行必须带标签");
        }
        indent = Math.max(0, indent);
    }

    /** 无图标语义行构造，兼容既有调用点。 */
    public DescriptionLine(Kind kind, Tone tone, @Nullable Component label, Component text, int indent) {
        this(kind, tone, label, text, indent, null);
    }

    /** 面板标题行。 */
    public static DescriptionLine title(Component text) {
        return new DescriptionLine(Kind.TEXT, Tone.TITLE, null, text, 0, null);
    }

    /** 带行首图标的面板标题行。 */
    public static DescriptionLine title(@Nullable UiIcon icon, Component text) {
        return new DescriptionLine(Kind.TEXT, Tone.TITLE, null, text, 0, icon);
    }

    /** 分区标题行。 */
    public static DescriptionLine section(Component text, int indent) {
        return new DescriptionLine(Kind.SECTION, Tone.SECTION, null, text, indent, null);
    }

    /** 标签 + 取值行。 */
    public static DescriptionLine field(Component label, Component text, Tone tone, int indent) {
        return new DescriptionLine(Kind.FIELD, tone, label, text, indent, null);
    }

    /** 带行首图标的标签 + 取值行。 */
    public static DescriptionLine field(@Nullable UiIcon icon, Component label, Component text, Tone tone, int indent) {
        return new DescriptionLine(Kind.FIELD, tone, label, text, indent, icon);
    }

    /** 条目行。 */
    public static DescriptionLine entry(Component text, Tone tone, int indent) {
        return new DescriptionLine(Kind.ENTRY, tone, null, text, indent, null);
    }

    /** 带行首图标的条目行。 */
    public static DescriptionLine entry(@Nullable UiIcon icon, Component text, Tone tone, int indent) {
        return new DescriptionLine(Kind.ENTRY, tone, null, text, indent, icon);
    }

    /** 普通文本行。 */
    public static DescriptionLine text(Component text, Tone tone, int indent) {
        return new DescriptionLine(Kind.TEXT, tone, null, text, indent, null);
    }

    /** 带行首图标的文本行。 */
    public static DescriptionLine text(@Nullable UiIcon icon, Component text, Tone tone, int indent) {
        return new DescriptionLine(Kind.TEXT, tone, null, text, indent, icon);
    }

    /** 说明行：整行使用弱化语气。 */
    public static DescriptionLine note(Component text, int indent) {
        return new DescriptionLine(Kind.TEXT, Tone.NOTE, null, text, indent, null);
    }

    /** 带行首图标的弱化说明行。 */
    public static DescriptionLine note(@Nullable UiIcon icon, Component text, int indent) {
        return new DescriptionLine(Kind.TEXT, Tone.NOTE, null, text, indent, icon);
    }

    /** 纯间距行。 */
    public static DescriptionLine spacer() {
        return new DescriptionLine(Kind.SPACER, Tone.NOTE, null, Component.empty(), 0, null);
    }

    /** 段间水平分隔线。 */
    public static DescriptionLine divider() {
        return new DescriptionLine(Kind.DIVIDER, Tone.NOTE, null, Component.empty(), 0, null);
    }
}
