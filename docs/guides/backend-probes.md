# 后端开发探针使用与设计指南

## TL;DR

- 后端探针在无玩家独立 NeoForge 开发服务端存档中，通过**真实游戏生命周期 + 观测空接缝注入**验证规则加载、转化结算、跨重启恢复、并发落盘与调度性能。
- 探针仅存在于开发源集，通过构建期打包检查确保零测试代码与夹具渗入正式发布产物。
- **何时使用**：仅在用户明确要求运行探针时执行；选择能验证本次改动的最小单场景或专项序列。

## 1. 设计原理与隔离边界

### 为什么这样设计

1. **生产零污染（空接缝注入）**：生产核心仅调用无状态的空观测接口；开发阶段由探针宿主在服务端启动前注入真实事件收集器与受控故障触发器，避免为了测试在主业务逻辑中塞入 `if (isTest)` 分支。
2. **业务真相优先于日志无异常**：探针不以“构建成功、命令返回 0、无报错日志”作为通过依据，而是核对真实世界实体存量、持久化台账守恒等式（`初始 = 消耗 + 已交付 + 待交付`）以及预期的结构化观测事件次数。
3. **跨进程验证真实持久化边界**：针对“中断后重启恢复交付”链路，单进程内存重启无法验证序列化落盘；探针编排采用双 JVM 进程串联同一隔离存档，首进程构造中断现场并正常停服写盘，次进程重启后由正式恢复器完成交付并核对账目。
4. **调度与性能独立观测**：结合独立采样线程的 CPU/内存/GC 曲线与主线程逐 tick 分类耗时，将原版服务端 tick 与模组自身运行时开销剥离对比，避免逐实体功能日志扰动性能基线。

## 2. 如何选择与运行探针

按改动影响范围选取最小集合，在仓库根目录运行（每次运行均在构建目录下生成独立隔离存档与日志）：

| 改动影响范围 | 推荐探针选择 | 验证目标要点 |
|---|---|---|
| 单一条件、效果或特定规则边界 | 对应单场景 `run/<name>` 或自定义定向场景 | 精准覆盖新机制，避免跑完全量耗时序列 |
| 单条后端核心链路修改 | 对应专项序列（如 `natural`、`settlement`、`loading`、`recovery`、`save`、`budget`、`damage`、`state`） | 验证整条链路的因果与兜底边界 |
| 跨链路公共核心逻辑（如调度器、宿主生命周期） | 精选核心集 `core` | 串联全部功能链路（含双进程重启恢复验证） |
| 性能优化或耗时排查 | 单项负载 `bench/<name>` 或性能基线组 `performance` | 对比空载、未匹配、条件未命中、转化与重载风暴四档开销 |
| 修改探针断言器、退出路径或新增探针 | 所改集合加上 `-Negative` 参数 | 验证负控对照场景必须明确判定失败并非零退出 |

```powershell
# 查看全部可选序列与单场景，不启动服务端
powershell -ExecutionPolicy Bypass -File tools/run-probes.ps1 -List

# 运行单个场景或专项链路
powershell -ExecutionPolicy Bypass -File tools/run-probes.ps1 -Chain run/convert
powershell -ExecutionPolicy Bypass -File tools/run-probes.ps1 -Chain settlement

# 性能负载采集与基线对比（基线目录取自之前运行输出的产物路径）
powershell -ExecutionPolicy Bypass -File tools/run-probes.ps1 -Chain bench/convert -CompareTo <基线目录>

# 验证探针失败捕获与退出码（预期以非 0 退出）
powershell -ExecutionPolicy Bypass -File tools/run-probes.ps1 -Chain save -Negative
```

- **结果核对**：成功运行要求进程正常退出、报告与断言集非空且全部通过、无未完成遗留步骤；功能失败或采样丢失均以非零码退出。性能采集会同步生成离线 `performance.html` 与原始统计文件供基线增幅比对。

## 3. 如何设计与撰写新探针

撰写新探针时优先采用**声明式场景（JSON）**，仅当需要构造复杂原版伤害调用、持久化账本跨进程状态或真实文件并发锁竞态时，才编写代码级世界集成步骤：

1. **先定义“要捕获什么故障”**：每个新场景必须明确对应一个具体的回归风险（例如“催化剂被挤出原位后是否仍能正确按预留支付”），禁止编写只验证“不崩溃”的空泛用例。
2. **最小隔离输入**：场景规则只覆盖本轮测试物品并走正式编解码与语义校验路径；需要模拟异常恢复或并发失败时，通过声明式 `faults` 挂载到受控观测接缝（如步骤执行前、准备阶段、取消回调或重载应用前），并在后置断言中同时核对**预期故障确实被注入**与**业务最终守恒成立**。
3. **断言设计准则**：
   - 使用确定性的业务终态与事件计数器断言（如最终世界产物数量、待交付余额归零、关键观测事件精确触发次数），避免依赖脆弱的绝对耗时或未归一化的平台随机数。
   - 性能负载场景必须搭配同实体数量、同网格密度的空白对照（如空载、未匹配物品、恒不成立检查），避免误把原版实体 tick 成本算进模组开销。
4. **登记与同步校验**：新增场景或序列须登记在开发资源的清单与统一序列目录中；若新增或修改了序列定义，需运行目录同步命令刷新下方受管目录表，并通过 `python tools/check-all.py` 的一致性检查。

## 序列目录

<!-- probe-catalog:start -->
| 序列 | 用途 | 直接步骤 |
|---|---|---|
| core | 精选功能链路 | sequence:natural, sequence:settlement, sequence:damage, sequence:recovery, sequence:loading, sequence:budget, sequence:state, sequence:save |
| natural | natural | scene:priority, scene:expiry |
| settlement | settlement | scene:source_cost, scene:catalyst_limited, scene:delay |
| damage | damage | world:damage |
| recovery | recovery | scene:prepare_failure, scene:settlement_failure_recovery |
| loading | loading | world:loading |
| budget | budget | world:budget |
| state | state | world:state |
| save | save | world:save |
| performance | performance | bench:baseline, bench:unmatched, bench:condition_miss, bench:convert, bench:reload_storm |
| p0 | p0 | bench:baseline |
| p1 | p1 | scene:convert, scene:stack, scene:delay, scene:expiry |
| p2 | p2 | scene:retry, scene:priority, scene:excluded, scene:source_cost, scene:rebate, scene:insufficient, scene:outcome_priority, scene:round_robin, scene:multi_effect, scene:chance_skip, scene:condition_tree, scene:catalyst, scene:catalyst_limited, scene:reload |
| p3 | p3 | bench:baseline, bench:normal, bench:converted, bench:convert, bench:retry, bench:normal, bench:converted, bench:convert, bench:retry, bench:normal, bench:converted, bench:convert, bench:retry, bench:normal, bench:converted, bench:convert, bench:retry |
| p4 | p4 | bench:baseline, bench:normal, bench:converted, bench:retry |
<!-- probe-catalog:end -->

## 相关文档

- [快速上手与避坑指南](../quickstart.md)
- [核心技术方案与设计权衡](../architecture/design-decisions.md)
- [GUI 开发探针指南](gui-probes.md)
