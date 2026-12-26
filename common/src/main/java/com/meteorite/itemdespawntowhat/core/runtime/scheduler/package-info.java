/**
 * 共享 tick 调度器实现：单一服务器实例按维度与任务种类公平轮转，受时间软预算与工作单位上限约束。
 * <p>仅依赖调度契约与配置读取，不感知具体规则模型与加载逻辑。
 */
package com.meteorite.itemdespawntowhat.core.runtime.scheduler;
