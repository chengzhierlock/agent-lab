package com.agentlab.retrieval.postprocessor;

import com.agentlab.retrieval.model.RetrievedChunk;
import com.agentlab.retrieval.model.SearchChannelResult;
import com.agentlab.retrieval.model.SearchContext;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 最终截断：按分数降序取 contextTopK 条。
 *
 * <p>这是后处理链的"直通实现"——第一版只有一路召回、暂无重排，
 * 它做的就是把结果收窄到进 LLM 的条数。等加了 RRF 融合和重排，
 * 它仍然是链尾的最后一道闸（因为那时前面的处理器会把顺序打乱）。</p>
 *
 * <p>order=1000 保证它最后执行，其他处理器的 order 都排在它前面。</p>
 */
@Slf4j
@Component
public class ContextTopKPostProcessor implements SearchResultPostProcessor {

    @Override
    public String getName() {
        return "contextTopK";
    }

    @Override
    public int getOrder() {
        return 1000;
    }

    @Override
    public List<RetrievedChunk> process(List<RetrievedChunk> chunks,
                                        List<SearchChannelResult> results,
                                        SearchContext context) {
        if (chunks.size() <= context.budget().contextTopK()) {
            return chunks;
        }
        List<RetrievedChunk> sorted = new ArrayList<>(chunks);
        sorted.sort(Comparator.comparing(RetrievedChunk::getScore).reversed());
        List<RetrievedChunk> kept = new ArrayList<>(sorted.subList(0, context.budget().contextTopK()));
        log.info("上下文截断: {} -> {} 条", chunks.size(), kept.size());
        return kept;
    }
}
