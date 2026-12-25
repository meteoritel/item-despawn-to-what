package com.meteorite.itemdespawntowhat.client.ui.screen;

import com.meteorite.meteosuikit.api.input.UiChildren;
import com.meteorite.meteosuikit.api.input.UiInputContainer;
import com.meteorite.meteosuikit.api.input.UiInputTarget;
import com.meteorite.meteosuikit.api.layout.UiLayoutNode;
import com.meteorite.itemdespawntowhat.client.ui.widget.UiButton;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** 页面与公共 chrome 共用作用域，命中、Tab 与布局快照分别保留各自顺序。 */
final class EditorPageInputRoot implements UiInputContainer {
    private final UiChildren<UiInputTarget> members = new UiChildren<>();
    private final EditorPage page;
    private final UiButton themeButton;
    private final Supplier<List<UiLayoutNode>> headerNodes;

    EditorPageInputRoot(EditorPage page, UiButton themeButton, Supplier<List<UiLayoutNode>> headerNodes) {
        this.page = page;
        this.themeButton = themeButton;
        this.headerNodes = headerNodes;
        members.add(page);
        members.add(themeButton);
        members.setTabOrder(themeButton, -1);
    }

    /** 页面和 chrome 的唯一成员登记。 */
    @Override
    public UiChildren<UiInputTarget> inputChildren() {
        return members;
    }

    /** 汇集活动页、顶部栏状态标签与外观按钮的布局节点，供 UiScreen.layoutNodes() 统一投影。 */
    @Override
    public List<UiLayoutNode> layoutNodes() {
        List<UiLayoutNode> nodes = new ArrayList<>(page.layoutNodes());
        nodes.addAll(headerNodes.get());
        nodes.addAll(themeButton.layoutNodes());
        return nodes;
    }
}
