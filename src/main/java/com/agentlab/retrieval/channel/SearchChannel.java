package com.agentlab.retrieval.channel;

import com.agentlab.retrieval.model.SearchChannelResult;
import com.agentlab.retrieval.model.SearchChannelType;
import com.agentlab.retrieval.model.SearchContext;

import java.util.List;

/**
 * 检索通道接口：一种检索策略就是一个实现。
 *
 * <p>对应 ragent 的 SearchChannel.java。这是"以后能加第二路、第三路"的关键：
 * 引擎只认这个接口，不认具体实现类。新增关键词检索 = 新增一个实现类，
 * 引擎和后处理链一行不用改（Spring 会自动把它注入进通道列表）。</p>
 *
 * <p>三个方法的设计意图：</p>
 * <ul>
 *   <li>isEnabled — 通道自己决定这次查不查（比如没配 ES 就跳过关键词路）</li>
 *   <li>search — 干活</li>
 *   <li>emptyResult — 失败/超时时的统一降级形状，保证"空结果"长什么样全站一致</li>
 * </ul>
 */
public interface SearchChannel {

    /** 通道名，日志和结果归因用 */
    String getName();

    /** 本次检索是否启用该通道 */
    boolean isEnabled(SearchContext context);

    /** 执行检索 */
    SearchChannelResult search(SearchContext context);

    /** 通道类型 */
    SearchChannelType getType();

    /**
     * 空结果交卷。default 方法：所有通道共用这一份实现，
     * 失败和超时都调它，上层融合不用写 if-else 判断"这个通道是不是挂了"。
     */
    default SearchChannelResult emptyResult(long latencyMs) {
        return new SearchChannelResult(getType(), getName(), List.of(), latencyMs);
    }
}
