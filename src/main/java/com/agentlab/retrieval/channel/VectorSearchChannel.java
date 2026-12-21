package com.agentlab.retrieval.channel;

import com.agentlab.retrieval.model.RetrievedChunk;
import com.agentlab.retrieval.model.SearchChannelResult;
import com.agentlab.retrieval.model.SearchChannelType;
import com.agentlab.retrieval.model.SearchContext;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Locale;

/**
 * 向量检索通道：问题向量 → pgvector 余弦相似度 → top-K 块。
 *
 * <p>第一版唯一的通道实现，但严格按 SearchChannel 接口写——以后加关键词通道时，
 * 引擎和后处理链都不用动。</p>
 *
 * <p>SQL 对应 ragent 的 PgVectorRetrieverService：</p>
 * <pre>
 *   1 - (embedding &lt;=&gt; ?::vector) AS score   -- 余弦相似度（越大越相关）
 *   ORDER BY embedding &lt;=&gt; ?::vector           -- 距离升序 = 相似度降序
 * </pre>
 * <p>必须显式 ?::vector 转型，否则 JDBC 传的是 String，PG 不认。
 * HNSW 索引 vector_cosine_ops 和 &lt;=&gt; 运算符配套，索引才会走。</p>
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class VectorSearchChannel implements SearchChannel {

    private final JdbcTemplate jdbcTemplate;

    @Override
    public String getName() {
        return "vector";
    }

    @Override
    public SearchChannelType getType() {
        return SearchChannelType.VECTOR;
    }

    @Override
    public boolean isEnabled(SearchContext context) {
        // 没向量就没法做向量检索。后面加意图路由时可以在这里按 query 决定是否跳过
        return context.queryVector() != null && context.queryVector().length > 0;
    }

    @Override
    public SearchChannelResult search(SearchContext context) {
        long start = System.currentTimeMillis();
        String vectorLiteral = toVectorLiteral(context.queryVector());

        String sql = """
                SELECT id, doc_id, kb_id, content,
                       1 - (embedding <=> ?::vector) AS score
                FROM t_chunk
                WHERE kb_id = ? AND embedding IS NOT NULL
                ORDER BY embedding <=> ?::vector
                LIMIT ?
                """;

        List<RetrievedChunk> chunks = jdbcTemplate.query(sql, (rs, rowNum) -> {
            RetrievedChunk chunk = new RetrievedChunk();
            chunk.setChunkId(rs.getString("id"));
            chunk.setDocId(rs.getString("doc_id"));
            chunk.setKbId(rs.getString("kb_id"));
            chunk.setContent(rs.getString("content"));
            chunk.setScore(rs.getFloat("score"));
            // rank 是通道内原始名次，从 0 开始。RRF 融合按它算分，不按 score
            chunk.setRank(rowNum);
            chunk.setChannel(getName());
            return chunk;
        }, vectorLiteral, context.kbId(), vectorLiteral, context.budget().recallBudget());

        long latency = System.currentTimeMillis() - start;
        log.info("向量检索完成: kbId={}, hits={}, latency={}ms", context.kbId(), chunks.size(), latency);
        return new SearchChannelResult(getType(), getName(), chunks, latency);
    }

    /**
     * float[] → pgvector 字面量 '[0.1,0.2,...]'。
     * 和 IngestionService 里的 toVectorLiteral 逻辑一致（那边入库、这边查询），
     * 第一版各自持有；等第三个地方要用时再抽公共工具，避免提前过度设计。
     */
    private static String toVectorLiteral(float[] vector) {
        StringBuilder sb = new StringBuilder(vector.length * 9 + 2);
        sb.append('[');
        for (int i = 0; i < vector.length; i++) {
            if (i > 0) {
                sb.append(',');
            }
            sb.append(String.format(Locale.ROOT, "%.6f", vector[i]));
        }
        sb.append(']');
        return sb.toString();
    }
}
