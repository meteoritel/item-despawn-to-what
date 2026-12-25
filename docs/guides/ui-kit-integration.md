---
title: UI kit 接入指南
layer: 5
audience: 在 itemDespawn 中消费 Meteo's UI Kit 的客户端开发者
authority: common/src/main/java/com/meteorite/itemdespawntowhat/client/ui、gradle.properties、meteos-ui-kit/docs/integration.md
---

# UI kit 接入指南

## 依赖配置

在宿主 `gradle.properties` 固定 `meteos_ui_kit_version`。仓库只为 `com.meteorite.meteosuikit` 开启 exclusive content，默认指向远程 Maven（`https://meteoritel.github.io/meteo-s-ui-kit/`），本地覆盖可通过 `idtw_ui_kit_maven_dir`（或 alpha 阶段经用户级 `meteos_ui_kit_maven_dir`）注入。

- common：`compileOnly com.meteorite.meteosuikit:meteos-ui-kit-common-1.21.1:<version>`。
- Fabric：`modImplementation` 平台坐标并 `include`，`fabric.mod.json` 声明精确版本依赖。
- NeoForge：`implementation` 平台坐标并 `jarJar`，使用 `[<version>]` 的精确版本范围与偏好，`neoforge.mods.toml` 声明客户端精确依赖。

完整发布命令和产物核对见独立库的 `meteos-ui-kit/docs/integration.md`。

## 页面接入

从库的 `.api` 包导入 `UiScreen`、`UiThemedScreen`、布局、输入、控件、文本和渲染类型。页面根拥有稳定的 `UiInputRouter` 和 `UiInputScope`，在准备布局后刷新焦点并选择当前作用域；鼠标、键盘和字符事件沿同一作用域派发，未消费的事件回退给原版父类。

自绘视口通过 `coversWheel` 声明裁剪范围，普通容器直接使用成员树。按压和悬停通过 `hitTest` 提供焦点、提示和行信息。屏幕坐标内容使用 `UiScrollContainer` 同步实际偏移和子控件位置，私有包装沿同一内容分支传递 `advanceFrame` 和 `scopeExited`。

业务页面保留业务状态和本地化 key。主题由宿主 `UiHostThemes` 提供，库只接收语义样式来源；业务分页、规则草稿、权限和保存回执不进入库。

## 预览接入

`PreviewIcons` 把业务值转换成 `PreviewSubject`，通过 `PreviewPlatforms.geometry()` 创建 `PreviewScenes`。宿主线程池、场景、预算和业务世代仍由 `PreviewIcons` 持有；每个场景在关闭、世代变化或异常路径完成 `close`。

库平台入口自动安装 Geometry、Display accessor 和客户端 Mixin，并观察共享模型工作区。宿主平台代码不再保留 Geometry、副本 accessor 或库专用 Mixin。

`PreviewResources` 观察世界、语言和模型身份，只使 itemDespawn 的目录、规则预览与业务缓存失效；库负责共享 GPU 工作区的释放。页面关闭时按宿主策略保留近期场景，显式退出客户端由库事件入口统一释放。

## 原版容器

保留 `AbstractContainerScreen`、Menu 和 Slot 的父类关系。把 kit 控件作为覆盖内容接入唯一输入路由；bridge 消费事件时结束事件，否则回退到父类原版处理。卸载顺序是标记根卸载、关闭路由和覆盖、关闭宿主场景，再执行父类清理。

## 验证

```powershell
python -B tools/check-all.py
powershell -NoProfile -ExecutionPolicy Bypass -File tools/dsh-build.ps1 -Tasks build
```

宿主验证不读取独立库源码；发布物、POM、Gradle metadata、Fabric remap 和 NeoForge Jar-in-Jar 由库工程检查，游戏中的加载器、服务端和资源生命周期由验收矩阵记录。

## 相关文档

- [UI kit 消费模块](../modules/ui-kit.md)
- [客户端界面](../modules/client-ui.md)
- [依赖规则](../architecture/dependency-rules.md)
- `meteos-ui-kit/docs/integration.md`
