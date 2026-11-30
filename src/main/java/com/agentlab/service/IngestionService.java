package com.agentlab.service;

import com.agentlab.client.EmbeddingClient;
import com.agentlab.util.TextSplitter;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

/**
 * 入库编排：文件文本 → 切块 → 调 embedding → 写 t_document + t_chunk。
 *
 * <p>对应 ragent 的入库链路，但砍掉 Tika 解析 / 五步节点 / RocketMQ 事务消息，
 * 只留最本质的一条直线。整个方法一个事务：文档和块要么全进，要么全不进。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class IngestionService {

    private static final int CHUNK_SIZE = 500;
    private static final int DIM = 1536;

    private final JdbcTemplate jdbcTemplate;
    private final EmbeddingClient embeddingClient;

    /**
     * 上传一个文档：切块 → 批量向量化 → 落库。
     *
     * @return 切了几块
     */
    @Transactional(rollbackFor = Exception.class)
    public int ingest(String kbId, String docName, String content) {
        // ① 切块
        List<String> pieces = split(content);
        if (pieces.isEmpty()) {
            throw new IllegalArgumentException("文档内容为空，无可入库的块");
        }

        // ② 生成主键（UUID 去掉横线 = 32 位，对齐 VARCHAR(32)）
        String docId = newId();

        // ③ 先插文档记录，chunk_count 用切块数（冗余字段，列表页直接显示）
        jdbcTemplate.update(
                "INSERT INTO t_document(id, kb_id, doc_name, chunk_count, status) VALUES(?, ?, ?, ?, 'success')",
                docId, kbId, docName, pieces.size());

        // ④ 一次性批量调 embedding（所有块一起发，不是一块一次 HTTP）
        List<float[]> vectors = embeddingClient.embed(pieces);
        if (vectors.size() != pieces.size()) {
            throw new IllegalStateException("向量数与块数不符: vectors=" + vectors.size() + ", chunks=" + pieces.size());
        }

        // ⑤ 批量插块：float[] → pgvector 字面量 '[0.1,0.2,...]'，用 ?::vector 显式转型
        jdbcTemplate.batchUpdate(
                "INSERT INTO t_chunk(id, kb_id, doc_id, chunk_index, content, embedding) VALUES(?, ?, ?, ?, ?, ?::vector)",
                new BatchPreparedStatementSetter() {
                    @Override
                    public void setValues(PreparedStatement ps, int i) throws SQLException {
                        ps.setString(1, newId());
                        ps.setString(2, kbId);
                        ps.setString(3, docId);
                        ps.setInt(4, i);
                        ps.setString(5, pieces.get(i));
                        ps.setString(6, toVectorLiteral(vectors.get(i)));
                    }

                    @Override
                    public int getBatchSize() {
                        return pieces.size();
                    }
                });

        log.info("入库完成: kbId={}, docId={}, docName={}, chunks={}", kbId, docId, docName, pieces.size());
        return pieces.size();
    }

    /** 按字符数切块，带 10% 重叠，委托移植自 ragent 的 TextSplitter */
    private List<String> split(String content) {
        int overlap = CHUNK_SIZE / 10;
        return TextSplitter.split(content, CHUNK_SIZE, overlap);
    }

    private static String newId() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    /**
     * float[] → pgvector 文本字面量。
     * Locale.ROOT 固定小数点符号，避免某些 locale 把 '.' 变 ',' 导致 PG 解析失败；
     * 固定 6 位小数，避免 float 科学计数法（1.0E-4）让 vector 解析报错。
     */
    private static String toVectorLiteral(float[] vector) {
        if (vector.length != DIM) {
            throw new IllegalStateException("向量维度错误: " + vector.length + " != " + DIM);
        }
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
