package com.agentlab.model;

/**
 * 一条回答的来源引用，对应 t_citation 的一行。
 *
 * <p>刻意用 sourceType + sourceId 做多态关联，不写死 chunkId：现阶段是 kb_chunk，
 * 以后接网页、工具结果时同一张表就能装下，不用改表。score 可为 null（非检索来源）。</p>
 */
public record Citation(
        String sourceType,
        String sourceId,
        String title,
        String snippet,
        Double score
) {
}
