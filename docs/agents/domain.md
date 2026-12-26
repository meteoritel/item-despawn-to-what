# 领域文档

本项目采用 single-context 布局：根目录术语表 `GLOSSARY.md` 与 `docs/adr/`（索引见 [ADR 目录](../adr/README.md)）。

## 读取规则

探索代码前，读取根目录术语表，并读取与任务相关的 ADR。
判断改动落点与全局设计先读[系统架构总览](../architecture/overview.md)、[核心链路与运行机制](../architecture/core-flows.md)与[核心技术方案与设计权衡](../architecture/design-decisions.md)，全部索引见[开发者文档索引](../README.md)。

术语表与 ADR 均已存在；遇到术语缺口时先核对现有用语，再由 `domain-modeling` 确认后写入 `GLOSSARY.md`。

## 术语与决策

- 输出中的领域概念沿用术语表定义。
- 遇到术语缺口，核对现有项目用语，再交由 `domain-modeling` 明确。
- 方案与已有 ADR 冲突时，明确指出具体 ADR 和冲突原因，交由用户决定是否调整。
