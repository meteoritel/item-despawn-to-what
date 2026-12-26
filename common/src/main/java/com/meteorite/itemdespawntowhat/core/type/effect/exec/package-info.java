/**
 * 内置效果执行器与跨 tick 有界交付实现。
 * <p>长循环效果须在共享预算内分步推进并等待区块就绪，以真实写入量回执结算。
 */
package com.meteorite.itemdespawntowhat.core.type.effect.exec;
