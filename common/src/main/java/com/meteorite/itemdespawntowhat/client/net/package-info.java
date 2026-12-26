/**
 * 客户端编辑协议工作区：镜像服务端独占会话状态、心跳续租、分片重组及保存工单。
 * <p>仅在客户端主线程访问；不直接依赖编辑数据层与界面控件，通过注册槽通知界面开闭。
 */
package com.meteorite.itemdespawntowhat.client.net;
