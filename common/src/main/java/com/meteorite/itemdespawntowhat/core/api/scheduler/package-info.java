/**
 * 公共服务器 tick 预算与有界任务调度契约。
 * <p>长耗时操作与多实体遍历须拆分为有界单步，按实际世界操作量向本契约计费。
 */
package com.meteorite.itemdespawntowhat.core.api.scheduler;
