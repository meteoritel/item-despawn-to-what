---
title: Meteo's UI Kit consumer module
layer: 3
audience: 维护 itemDespawn 客户端界面、升级独立 UI 库的开发者
authority: common/src/main/java/com/meteorite/itemdespawntowhat/client/ui、meteos-ui-kit integration contract
---

# Meteo's UI Kit 消费模块

itemDespawn 通过 Maven 坐标消费独立的 `Meteo's UI Kit`。宿主只负责业务页面、主题、数据解释、预览内容和资源世代；通用排版、输入、控件、树、文本、数值、preview 场景和平台 Geometry 由库维护。

## 构建与依赖

- group：`com.meteorite.meteosuikit`
- 平台坐标：`meteos-ui-kit-fabric-1.21.1`、`meteos-ui-kit-neoforge-1.21.1`
- common 编译坐标：`meteos-ui-kit-common-1.21.1`
- 版本来自 `gradle.properties` 的 `meteos_ui_kit_version`，候选与正式版本默认从远程 Maven 获取，本地调试可通过 `idtw_ui_kit_maven_dir`（或 alpha 阶段经用户级 `meteos_ui_kit_maven_dir`）覆盖。
- common 使用 `compileOnly`；Fabric 使用 `modImplementation` 并 `include`，同时在 `fabric.mod.json` 锁定精确版本；NeoForge 使用 `implementation` 并通过 `jarJar` 与 `neoforge.mods.toml` 的 `[<version>]` 精确锁定兼容版本。

平台产物已经包含通用实现。宿主不展开库源码，也不注册库的 client Mixin 或 Geometry。发布和消费流程见[接入指南](../guides/ui-kit-integration.md)。

## 宿主职责

业务屏幕位于 `client/ui/screen`，业务控件和主题位于 `client/ui/widget`、`client/ui/theme`；它们从 `com.meteorite.meteosuikit.api` 导入公开类型。宿主保存编辑会话、业务分页、规则数据、菜单与槽位，并按页面拥有自己的 `UiInputRouter`、作用域、场景和 executor。

`PreviewIcons` 是业务 Adapter：它把规则内容解释成 `PreviewSubject`，通过 `PreviewPlatforms.geometry()` 创建库场景；`PreviewResources` 只维护宿主业务缓存的世界、语言和模型世代。库自身负责平台 Geometry、Display accessor、共享模型工作区的观察和客户端终止释放。

## 依赖边界

common 不引用 Fabric 或 NeoForge。平台源码只使用本端 loader API。宿主生产源码只能引用库的 `.api` 包，不能引用 `.internal`；平台 Mixin 只存在于库产物中。库的公开面、平台装配与发布物由独立库工程的检查和构建验证。

itemDespawn 的工具入口只检查宿主平台隔离、端隔离、文档、语言、GUI 契约和发布归档；库的 Interface 基线、依赖白名单和样例检查由 `meteos-ui-kit` 工程维护。

## 升级规则

升级时在宿主 `gradle.properties` 更新 `meteos_ui_kit_version`（与双端加载器元数据保持精确一致）并构建两个平台。`0.x` 同一 minor 保持源码、二进制和行为兼容；破坏性变更提升 minor 并提供迁移说明。

库初始化失败应在客户端启动阶段暴露明确错误；宿主不提供备用 Geometry 或重复安装入口。资源失效时先关闭宿主场景和业务缓存，库的共享绘制工作区由库事件入口释放。

## 相关文档

- [UI kit 接入指南](../guides/ui-kit-integration.md)
- [依赖规则](../architecture/dependency-rules.md)
- [客户端界面](client-ui.md)
- `meteos-ui-kit/docs/integration.md`
