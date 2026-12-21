package com.agentlab.retrieval.model;

import java.util.List;

/**
 * 单个通道的"交卷"：通道找了什么 + 自己叫什么 + 花了多久。
 *
 * <p>对应 ragent 的 SearchChannelResult。为什么不让通道直接返回 List&lt;RetrievedChunk&gt;？
 * 因为融合和归因需要知道"这批块是哪一路来的、几毫秒返回的"——把通道身份和耗时一起交出来，
 * 上层就不用猜。降级场景（超时/异常）也返回这个类型，形状全站统一。</p>
 *
 * @param channelType 通道类型枚举
 * @param channelName 通道名，日志和归因用
 * @param chunks      该通道召回的块，已按相关度降序、带 rank
 * @param latencyMs   耗时
 */
public record SearchChannelResult(SearchChannelType channelType,
                                  String channelName,
                                  List<RetrievedChunk> chunks,
                                  long latencyMs) {
}
