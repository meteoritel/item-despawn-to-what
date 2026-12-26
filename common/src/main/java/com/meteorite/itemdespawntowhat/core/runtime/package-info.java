/**
 * 转化运行时：掉落物追踪、门禁裁决、整堆结算与数量守恒、持久恢复及规则索引发布。
 * <p>世界读写与调度推进仅在服务端主线程运行；规则索引以不可变快照整体替换，不反向依赖命令与网络传输。
 */
package com.meteorite.itemdespawntowhat.core.runtime;
