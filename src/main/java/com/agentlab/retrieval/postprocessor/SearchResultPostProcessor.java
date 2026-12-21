package com.agentlab.retrieval.postprocessor;

import com.agentlab.retrieval.model.RetrievedChunk;
import com.agentlab.retrieval.model.SearchChannelResult;
import com.agentlab.retrieval.model.SearchContext;

import java.util.List;

/**
 * 检索结果后处理接口：对多通道结果做统一的加工。
 *
 * <p>对应 ragent 的 SearchResultPostProcessor.java。设计要点：
 * process 除了拿到当前块列表，还拿到原始的多通道结果 results 和 context。
 * 这样去重、融合、归因都能拿到需要的元信息，不用把通道身份塞进 chunk 里污染数据契约。</p>
 *
 * <p>处理器按 getOrder 从小到大串成链，前一个的输出是后一个的输入——
 * 和 Spring 的 FilterChain 是同一个套路。</p>
 */
public interface SearchResultPostProcessor {

    /** 处理器名，日志用 */
    String getName();

    /** 优先级，数字越小越先执行 */
    int getOrder();

    /** 本次是否启用（比如没配重排模型就跳过重排处理器） */
    default boolean isEnabled(SearchContext context) {
        return true;
    }

    /**
     * @param chunks  当前块列表（上一个处理器的输出）
     * @param results 原始多通道结果，拿通道元信息用
     * @param context 检索上下文（预算、query 等）
     * @return 处理后的块列表
     */
    List<RetrievedChunk> process(List<RetrievedChunk> chunks,
                                 List<SearchChannelResult> results,
                                 SearchContext context);
}
