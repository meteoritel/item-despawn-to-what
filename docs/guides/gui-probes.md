# GUI 开发探针使用与设计指南

## TL;DR

- GUI 探针在真实 NeoForge 开发客户端中，通过**语义控件选择器 + 布局快照断言 + 按需截屏**自动验证界面交互、焦点导航、排版边界与视觉呈现。
- 探针遵循“能用结构断言不截全屏、能进孤立组件展台不进世界”的分层原则；实际交互手感最终仍由用户实机确认。
- **何时使用**：仅在用户明确要求验证客户端交互或视觉外观时按影响面最小运行。

## 1. 设计原理与架构约束

### 为什么这样设计

1. **语义定位替代脆弱坐标点击**：界面元素通过排版快照导出真实的控件类型、本地化文本键、启用态与裁剪后逻辑矩形；用例以语义选择器（类型、本地化键、父作用域边界）而非死像素坐标定位目标，避免窗口缩放或文案微调导致大量误报。
2. **结构化断言优先，按需显式截图**：值变化、按钮启用态、弹窗遮罩拦截与窗口越界均通过零截图的结构化查询瞬间断言；仅当需要核查视觉外观、裁剪溢出、缩放表现或换肤样式时，才显式插入截图步骤并生成原始像素分页拼图与离线 HTML 报告。
3. **开发工作台分层隔离**：针对纯控件交互、组合模态与独立 UI Kit 能力的验证，可直接从标题画面按 **Ctrl+F8** 进入调试工作台的独立场景进行验证，无需加载游戏存档，大幅缩短反馈周期；仅规则场景、图标预览与完整规则编辑器集成才接入测试存档。
4. **渲染稳态采样**：截图动作等待资源加载遮罩消失且连续两帧布局签名完全稳定后，从已完成渲染的帧缓冲中同步采集全尺寸与逻辑尺寸图像，彻底消除半帧撕裂与偶发闪烁。

## 2. 如何使用与选择用例

探针运行依赖真实的图形桌面会话与开发目录本地组件准备；运行过程中会自动备份与还原客户端配置，支持复用已运行客户端加快迭代。

| 改动影响范围 | 推荐验证策略与入口 | 说明 |
|---|---|---|
| 单个通用控件、滚动、焦点或局部交互 | 接入调试工作台“组件展台 / 组合交互”，仅运行对应单用例 | 无需进入世界，直接指定对应场景启动即可 |
| 规则编辑器页面装配、表单联动、条件画布或换肤 | 运行对应的编辑器专项用例（如列表、新建、条件树、结果、换肤用例） | 配合轻量测试存档，聚焦单条交互链路 |
| 新增控件或修剪小问题，避免全量跑图 | 使用 `-Cases` 指向临时专用用例目录，只写最小动作与断言 | 验证完即收手，无需触发完整回归截图 |
| 大范围 UI 架构或共享呈现清单调整 | 运行默认用例集全量回归并核对视觉拼图 | 确保 1x/2x/3x 缩放下均无重叠、裁切错位与焦点丢失 |

```powershell
# 首次准备客户端自动驱动依赖
powershell -ExecutionPolicy Bypass -File tools/gui-probes/setup.ps1

# 仅运行指定工作台或编辑器用例（可加 -Reuse 复用已打开的开发客户端）
powershell -ExecutionPolicy Bypass -File tools/gui-probes/run-gui-probes.ps1 -Only workbench-gallery
powershell -ExecutionPolicy Bypass -File tools/gui-probes/run-gui-probes.ps1 -Reuse -Only editor-list -World test

# 运行专用最小用例目录，且在启动前离线校验契约合法性
powershell -ExecutionPolicy Bypass -File tools/gui-probes/run-gui-probes.ps1 -Cases .scratch/gui-check/cases
python tools/gui-probes/lib/run.py --run-dir .scratch/gui-check --only <name> --validate
```

## 3. 如何设计与撰写新探针

### 3.1 控件可测性接入规范

新编写的业务控件或自定义面板在设计阶段就应保证“无需猜测坐标即可被探针观测”：
- 为具备交互语义的控件接入统一布局快照节点导出，准确声明其可见区域、文本内容、可交互启用态与唯一语义标签（优先复用本地化文本或无障碍名称）。
- 保证弹窗或遮罩层激活时正确阻断底层作用域的命中查询，使得基于祖先作用域的选择器能够自然感知到遮罩遮挡。

### 3.2 声明式用例撰写规范

每条用例为一个独立 JSON 文件，由起点（`start`）与有序步骤（`steps`）组成：

1. **最小起点原则**：能在组件展台或独立场景验证的，绝不声明重型游戏世界起点；若需要规则编辑器环境，显式指定测试存档名称。
2. **选择器唯一性**：定位点击、输入或滚轮操作目标时，选择器必须精确命中唯一可见节点（命中零个或多个均直接判失败）；必要时利用 `within` 限定在特定容器或卡片内查找，利用 `has_text` 匹配带动态参数的本地化文案。
3. **异步等待与断言配对**：涉及网络通信、草稿节流或资源加载的后续检查，使用带轮询超时的 `wait_for` 步骤收敛状态；使用 `capture` + `value_changed` 验证状态确实发生迁移，使用 `geometry_inside` 守护小窗口下的边界溢出底线。
4. **本地化键优先**：期望文案优先采用 `expected_lang` 引用标准语言键而非写死英文硬编码，保证与双语资源同步校验一致；修改或新增用例后执行 `--validate` 离线校验契约。

示例：一个不触发任何截图、直接验证展台按钮增量与禁用状态的最小用例（可配合 `-Cases` 使用）：

```json
{
  "name": "gallery-control-check",
  "start": {"kind": "scene", "scene": "gallery"},
  "steps": [
    {"action": {"kind": "click", "selector": {"kind": "CONTROL", "lang": "gui.itemdespawntowhat.debug.workbench.increment"}}},
    {"assert": {"name": "禁用按钮保持不可交互", "kind": "node_enabled", "selector": {"kind": "CONTROL", "lang": "gui.itemdespawntowhat.debug.workbench.disabled"}, "expected": false}}
  ]
}
```

## 用例契约

<!-- gui-case-contract:start -->
| 类别 | 名称 | 字段/判定 |
|---|---|---|
| start | editor | new_rule: boolean |
| start | workbench | 无附加字段 |
| start | scene | scene*: string |
| action | click | selector*: selector |
| action | type | text: string, unique_text: boolean |
| action | clear | 无附加字段 |
| action | key | code*: integer, modifiers: integer |
| action | resize | width*: integer, height*: integer, scale: integer |
| action | scroll | selector*: selector, delta*: number |
| action | drag | selector*: selector, from*: number, to*: number, axis: string |
| action | press | selector*: selector, at*: number, axis: string |
| action | release | 无附加字段 |
| query | screen_title | 无附加字段 |
| query | window | 无附加字段 |
| query | layout | 无附加字段 |
| query | workspace | 无附加字段 |
| query | nodes | selector: selector |
| query | count | selector: selector |
| query | text | selector: selector |
| query | enabled | selector: selector |
| query | rect | selector: selector |
| assertion | text_present | 节点数量至少一项 |
| assertion | text_absent | 节点数量为零 |
| assertion | text_count | 节点数量精确相等 |
| assertion | node_enabled | boolean 启用态精确相等 |
| assertion | geometry_inside | 原始矩形位于逻辑窗口内 |
| assertion | value_equals | JSON 类型与值相等 |
| assertion | value_changed | 与本例 capture 不同 |

星号表示必需字段。start 公共字段为 world、timeout_seconds；scene 取值：gallery、interactions、previews、rule_scene。
selector 字段：kind、lang、text、lang_any、text_any、enabled、within、has_text；within 仅含 kind/lang/text。
lang/text/lang_any/text_any 要求整段文本相等；has_text 在节点自身与后代文本中做子串匹配，适合带参数的本地化文本。
wait_for 的轮询期限由步骤级 timeout_ms 控制，默认 2500ms；断言对象内的同名兼容字段保留校验，不改变该期限。
expected、expected_lang、expected_capture 是互斥期望来源；capture 引用必须在同例前序步骤中存在。
<!-- gui-case-contract:end -->

## 相关文档

- [探针工具说明](../../tools/gui-probes/README.md)
- [后端开发探针指南](backend-probes.md)
- [快速上手与避坑指南](../quickstart.md)
