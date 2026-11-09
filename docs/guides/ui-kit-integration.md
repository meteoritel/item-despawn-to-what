---
title: UI kit 接入指南
layer: 5
audience: 使用 kit 装配普通页面、原版容器和预览内容的客户端开发者
authority:
  - common/src/main/java/com/meteorite/itemdespawntowhat/client/ui/kit/api
  - common/src/dev/java/com/meteorite/itemdespawntowhat/client/debug/kit
  - common/src/main/java/com/meteorite/itemdespawntowhat/client/ui/shared/PreviewResources.java
  - fabric/src/main/java/com/meteorite/itemdespawntowhat/client
  - neoforge/src/main/java/com/meteorite/itemdespawntowhat/client
---

# UI kit 接入指南

## TL;DR

- 普通页面使用 `UiScreen` 或 `UiThemedScreen`；保留原版容器继承关系时组合唯一的 router 与 `UiInputBridge`。
- 输入与绘制共享准备后的布局、稳定作用域和同一坐标系；网格与文档使用各自的内容几何入口。
- 根管理主题发布与资源生命周期；preview 的场景、线程池、共享绘制工作区和平台装配各有明确所有者。

## 适用对象

从 `kit.api` 装配客户端界面的宿主开发者。能力归属见 [UI kit 模块](../modules/ui-kit.md)，具体参数、不变式与异常以链接源码的 JavaDoc 为准。

## 普通 Screen

继承 [UiScreen](../../common/src/main/java/com/meteorite/itemdespawntowhat/client/ui/kit/api/control/UiScreen.java)，由根稳定持有控件、页面和覆盖面的作用域。`inputScope` 返回当前页或顶层覆盖面的稳定实例；结构与导航配置改变时更新实际成员，焦点由作用域按版本收集。

在 `prepareUi` 接纳业务快照和待发布主题，在 `layoutUi` 更新几何。绘制入口依次处理资源失效、每帧动画、准备、布局与选域，再调用内容绘制。事件入口先准备和布局，派发后再次准备并同步作用域；动画只在绘制帧推进。使用模态栈时，在选域与命中之前调用其准备入口。

[UiThemedScreen](../../common/src/main/java/com/meteorite/itemdespawntowhat/client/ui/kit/api/control/UiThemedScreen.java) 组合原版背景与主题窗口，内容 hook 绘制标题和业务区域。默认 Context 由屏幕创建；宿主注入 Context 时，背景与控件共享该实例。需要自定义背景时覆写背景 hook。

resize 保留控件和编辑模型，只重排几何。在资源失效 hook 中刷新根拥有的文本、文档与纹理缓存；在释放 hook 中关闭根拥有的资源。`removed` 先结束 router，再释放根资源和共享模型工作区。可运行装配见 [KitShowcaseScreen](../../common/src/dev/java/com/meteorite/itemdespawntowhat/client/debug/kit/KitShowcaseScreen.java)。

## 保留原版容器父类

[KitContainerExample](../../common/src/dev/java/com/meteorite/itemdespawntowhat/client/debug/kit/KitContainerExample.java) 保留 `AbstractContainerScreen<InventoryMenu>`、实际 Menu 和 Slot，由原版管理槽位与拖放状态。宿主持有唯一的 [UiInputRouter](../../common/src/main/java/com/meteorite/itemdespawntowhat/client/ui/kit/api/input/UiInputRouter.java)，把它注入 [UiInputBridge](../../common/src/main/java/com/meteorite/itemdespawntowhat/client/ui/kit/api/input/UiInputBridge.java)，按以下顺序接入：

1. 准备模态内容、布局和呈现清单，刷新当前稳定作用域的焦点，再在该 router 上选域。
2. 指针位置与拖动增量换算到同一 GUI 逻辑坐标系；将事件交给 bridge。键盘与字符事件也在准备和选域之后派发。
3. bridge 返回 true 时结束事件；返回 false 时调用原版对应入口。派发结束同步覆盖面清单与活动域。
4. 原版绘制底页，覆盖面活动时屏蔽底页 hover 和 tooltip，再通过 `UiLayers` 呈现 kit 内容。
5. 卸载时先标记根已卸载，再关闭 bridge、清空覆盖内容并释放根资源，最后完成父类清理。回调关屏后的选域同步检查挂载状态。

bridge 综合派发前后阻断状态和 router 消费结果裁决回退。已由 kit 接住的按下保留鼠标键或键盘键配对，切域后的拖动和迟到释放继续被接住；释放先摘除根级配对再派发。router 切域仍结束旧目标，bridge 保存的只有回退归属。卸载清空配对，回调内卸载后也不会重新登记旧根按下。

原版手势状态由父类管理。宿主自己的业务返回动作和覆盖显示规则仍由宿主决定。样例入口为开发工作台 `kit_container`；文本模型与间隙网格分别通过工具栏打开模态。

## 固定网格与滚动坐标

宿主决定列数和分页，再创建不可变 [UiGridMetrics](../../common/src/main/java/com/meteorite/itemdespawntowhat/client/ui/kit/api/layout/UiGridMetrics.java)。配置稳定时复用实例；格子矩形相对内容原点，绘制、命中、布局快照、焦点框和滚动定位都读取这份度量。实际选择与业务键盘动作留在宿主。

组合 [UiScrollView](../../common/src/main/java/com/meteorite/itemdespawntowhat/client/ui/kit/api/control/UiScrollView.java) 时，用度量提供的内容高度更新滚动范围。命中先经过 `hitContentY` 的视口和滚动条门控，再以 `toContentX` 与返回的内容纵坐标查询网格。捕获拖动使用纯坐标转换，允许指针越过视口；普通命中沿可见区门控。绘制可使用视口裁剪与内容变换，或把内容矩形转回 GUI 坐标；裁剪与内容平移分别处理，裁剪入口成对恢复。

格子使用左闭右开口径，间隙和末行空格返回未命中。条目数与网格配置在各自入口验证，坐标越界按 JavaDoc 处理。宿主的可见行政策继续作用于最终展示和命中。

生产接入见 [UiCatalogGrid](../../common/src/main/java/com/meteorite/itemdespawntowhat/client/ui/widget/UiCatalogGrid.java)：列配置或条目数变化时缓存内容矩形，绘制帧直接读取；整行滚动、相邻行预取与列宽取整后的余白由目录保持。带间隙和末行空格的本地消费见 [KitGridExample](../../common/src/dev/java/com/meteorite/itemdespawntowhat/client/debug/kit/KitGridExample.java)。

## 文档与灯箱

[UiDocument](../../common/src/main/java/com/meteorite/itemdespawntowhat/client/ui/kit/api/layout/UiDocument.java) 的完整视口入口与 transform 共享矩形。内容版本控制节点接纳，布局脏标记与视口尺寸控制排版；移动视口、平移和缩放复用已有布局。字体或语言资源改变时使布局失效，业务内容改变时同时推进内容版本。同一版本保留已接纳内容。

Frame 的父行关系在各自内容列表内解释，父行必须指向同列表中更早的 Row，非法关系在接纳时抛出异常。宿主将 GUI 指针交给文档，由文档逐层换算 Frame 内容坐标。外层 pose 的平移与正向轴对齐缩放由宿主保持输入、布局快照与绘制一致；内容快照和 GUI 快照按使用场景选择。

[UiLightbox](../../common/src/main/java/com/meteorite/itemdespawntowhat/client/ui/kit/api/control/UiLightbox.java) 在输入选域前调用 `prepare`，准备视口、工具栏、读数与焦点集合，然后把稳定的 `layer` 放入呈现清单。宿主按同一清单绘制一次覆盖面；resize 保留内容缩放，首次打开和换内容执行 fit。关闭动作从呈现清单移除灯箱，内容持有的图标或场景资源由其所有者释放。组合样例见 [KitSurfacesExample](../../common/src/dev/java/com/meteorite/itemdespawntowhat/client/debug/kit/KitSurfacesExample.java)。

## 主题发布

根持有稳定 [UiThemeContext](../../common/src/main/java/com/meteorite/itemdespawntowhat/client/ui/kit/api/style/UiThemeContext.java)，控件共享来源身份，按 revision 刷新皮肤和布局度量。当前主题为不可变值；重复发布同一实例保持 revision。宿主通过角色和局部覆盖表达外观差异，控件继续保存自己的文本、选择与滚动状态。

运行时换主题使用 [UiThemePublication](../../common/src/main/java/com/meteorite/itemdespawntowhat/client/ui/kit/api/style/UiThemePublication.java) 保存最后一次请求，在根的准备点发布；活动域仍有指针捕获时等待手势结束。发布动作可以同时更新正文和画布 Context，随后重新布局与选域。关屏丢弃未发布请求；已选方案的持久范围由宿主决定。

## 资源所有权

| 资源 | 所有者及接入责任 |
|---|---|
| `PreviewScenes` | 宿主持有场景所有者，在渲染线程每帧包住底页和覆盖面的完整绘制，统一预算与异步交接；生命周期结束时 close，晚到结果由该所有者释放 |
| executor | 注入场景的宿主拥有线程池，跨场景复用与最终关闭由宿主安排；关闭场景与关闭线程池分别执行 |
| 共享模型工作区 | `UiRenderLayers` 管理渲染线程上的共享颜色与深度缓冲；根卸载、模型/世界资源失效及客户端终止调用 `releaseModels`，后续绘制按需重建 |
| `UiDotGrid` | 使用它的根或内容实例拥有动态纹理；资源重载调用 invalidate，卸载调用 close，再次打开创建新实例 |

[PreviewScenes](../../common/src/main/java/com/meteorite/itemdespawntowhat/client/ui/kit/api/preview/PreviewScenes.java) 的 `find` 只读查询已有场景，`request` 登记实际使用，`prefetch` 登记邻近内容。缺席与 `PreviewState` 的准备、不可用状态由宿主解释并绘制占位。`renderFrame` 每个所有者每帧调用一次，异常时仍完成帧末交接。Geometry 的方块和流体输出在宿主 executor 上运行，Adapter 按可并发的只读快照契约实现；实体状态准备、renderer 与 GPU 操作留在渲染线程。

工作区释放入口见 [UiRenderLayers](../../common/src/main/java/com/meteorite/itemdespawntowhat/client/ui/kit/api/render/UiRenderLayers.java)，点阵生命周期见 [UiDotGrid](../../common/src/main/java/com/meteorite/itemdespawntowhat/client/ui/kit/api/render/UiDotGrid.java)。独立样例由外层注入 preview 工厂，样例关闭自己创建的场景，线程池仍归工厂宿主。

## preview 平台装配

本项目以 [PreviewIcons](../../common/src/main/java/com/meteorite/itemdespawntowhat/client/ui/shared/PreviewIcons.java) 作为业务图标 Adapter，安装平台 Geometry 后创建场景。平台装配链如下：

| 平台 | Geometry 与安装入口 | Display 装配 |
|---|---|---|
| Fabric | [FabricPreviewGeometry](../../fabric/src/main/java/com/meteorite/itemdespawntowhat/client/FabricPreviewGeometry.java) 经 [ItemDespawnToWhatClient](../../fabric/src/main/java/com/meteorite/itemdespawntowhat/client/ItemDespawnToWhatClient.java) 调用 install | [DisplayPreviewAccessor](../../fabric/src/main/java/com/meteorite/itemdespawntowhat/mixin/client/DisplayPreviewAccessor.java) 在 [Mixin 配置](../../fabric/src/main/resources/itemdespawntowhat.mixins.json) 的 client 列表登记 |
| NeoForge | [NeoForgePreviewGeometry](../../neoforge/src/main/java/com/meteorite/itemdespawntowhat/client/register/NeoForgePreviewGeometry.java) 经 [ClientSetup](../../neoforge/src/main/java/com/meteorite/itemdespawntowhat/client/register/ClientSetup.java) 排入客户端初始化工作，再调用 install | [DisplayPreviewAccessor](../../neoforge/src/main/java/com/meteorite/itemdespawntowhat/mixin/client/DisplayPreviewAccessor.java) 在 [Mixin 配置](../../neoforge/src/main/resources/itemdespawntowhat.mixins.json) 的 client 列表登记 |

Geometry 的 `prepareEntity` 使用 accessor 建立 Display 的冻结渲染状态。创建场景前完成安装，未安装时 `PreviewIcons.createScenes` 显式报错。移植这个 Adapter 时一并接入本端 accessor、Mixin 配置和初始化入口。

[PreviewResources](../../common/src/main/java/com/meteorite/itemdespawntowhat/client/ui/shared/PreviewResources.java) 是本项目的资源世代所有者，观察世界、语言与模型身份；世代变化释放共享工作区，场景所有者按世代清理。Fabric 的 [InputEvents](../../fabric/src/main/java/com/meteorite/itemdespawntowhat/client/event/InputEvents.java) 与 NeoForge 的 [InputEvents](../../neoforge/src/main/java/com/meteorite/itemdespawntowhat/client/event/InputEvents.java) 在客户端 tick 驱动观察，在客户端终止时执行释放。独立场景调用方维护自己的世代并在失效时关闭旧所有者。

## 校验入口

公开成员基线、消费角色与外部依赖政策由 [UI kit 模块](../modules/ui-kit.md) 和 [依赖规则](../architecture/dependency-rules.md) 解释。按 [工具入口](../../tools/README.md) 执行源码机械校验与完整构建；`compileUiKitSamples` 使用 kit、原版和许可依赖独立编译样例，classpath 排除产品 main 输出。游戏中的槽位、切域、迟到释放、resize 与资源重载由实际操作验收。

## 相关文档

- [UI kit 模块](../modules/ui-kit.md)
- [客户端界面](../modules/client-ui.md)
- [文档体系](../README.md)
