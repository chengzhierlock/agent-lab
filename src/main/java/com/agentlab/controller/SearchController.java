package com.agentlab.controller;

import com.agentlab.client.EmbeddingClient;
import com.agentlab.retrieval.RetrievalEngine;
import com.agentlab.retrieval.model.RetrievedChunk;
import com.agentlab.retrieval.model.RetrievalBudget;
import com.agentlab.retrieval.model.SearchContext;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/**
 * 检索接口：POST /kb/{kbId}/search  body: {"query":"..."}
 *
 * <p>第一版只返回召回的块，不调 LLM——先把检索链路本身验证对。
 * 下一步接 LLM 时，这里改成"检索 → 拼 prompt → 问模型 → 返回答案"。</p>
 */
@RestController
@RequestMapping("/kb")
@RequiredArgsConstructor
public class SearchController {

    private static final int RECALL_BUDGET = 20;
    private static final int CONTEXT_TOP_K = 5;

    private final EmbeddingClient embeddingClient;
    private final RetrievalEngine retrievalEngine;

    @PostMapping("/{kbId}/search")
    public Map<String, Object> search(@PathVariable String kbId,
                                      @RequestBody Map<String, String> body) {
        String query = body.get("query");
        if (query == null || query.isBlank()) {
            throw new IllegalArgumentException("query 不能为空");
        }

        // ① 问题也走同一个 embedding 模型——入库和查询必须用同一个向量空间，否则余弦没意义
        float[] queryVector = embeddingClient.embed(List.of(query)).get(0);

        // ② 组装上下文。三段预算先都给 20 / 20 / 5，等加了重排再细分
        SearchContext context = new SearchContext(
                query, queryVector, kbId,
                new RetrievalBudget(RECALL_BUDGET, RECALL_BUDGET, CONTEXT_TOP_K));

        // ③ 跑检索链
        List<RetrievedChunk> chunks = retrievalEngine.retrieve(context);

        // ④ 只返回前端需要的字段。不用直接序列化 RetrievedChunk——
        // 数据契约和对外 API 解耦，以后加内部字段不会漏到响应里
        List<Map<String, Object>> hits = chunks.stream().map(chunk -> Map.<String, Object>of(
                "chunkId", chunk.getChunkId(),
                "docId", chunk.getDocId(),
                "content", chunk.getContent(),
                "score", chunk.getScore(),
                "channel", chunk.getChannel(),
                "rank", chunk.getRank())).toList();

        return Map.of("query", query, "kbId", kbId, "count", hits.size(), "hits", hits);
    }
}
