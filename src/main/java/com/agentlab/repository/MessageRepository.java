package com.agentlab.repository;

import com.agentlab.model.Citation;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;
import java.util.UUID;

/**
 * 消息与引用表的纯 SQL 层：只碰 t_message / t_citation，不含业务判断。
 *
 * <p>对应 t_message.seq 的序号分配用 MAX(seq)+1（单会话串行前提），
 * 并发写入同一会话时会撞 UNIQUE(conversation_id, seq)，现阶段先按简单方案落地，
 * 真出现并发再改为 t_conversation 上的原子自增列。</p>
 */
@Repository
@RequiredArgsConstructor
public class MessageRepository {

    private final JdbcTemplate jdbcTemplate;

    private static final RowMapper<StoredMessage> MESSAGE_ROW_MAPPER = (rs, rowNum) -> new StoredMessage(
            rs.getString("id"),
            rs.getInt("seq"),
            rs.getString("role"),
            rs.getString("content"));

    /** 会话内下一条消息的序号，从 1 开始 */
    public int nextSeq(String conversationId) {
        Integer max = jdbcTemplate.queryForObject(
                "SELECT MAX(seq) FROM t_message WHERE conversation_id = ?",
                Integer.class, conversationId);
        return max == null ? 1 : max + 1;
    }

    /** 追加一条消息；seq 由调用方按 nextSeq() 取好 */
    public void insertMessage(String id, String conversationId, int seq, String role, String content) {
        jdbcTemplate.update(
                "INSERT INTO t_message(id, conversation_id, seq, role, content) VALUES(?, ?, ?, ?, ?)",
                id, conversationId, seq, role, content);
    }

    /** 按 seq 严格顺序读整个会话的历史，供 P2 ContextAssembler 裁剪后拼进 ChatRequest */
    public List<StoredMessage> findByConversationId(String conversationId) {
        return jdbcTemplate.query(
                "SELECT id, seq, role, content FROM t_message WHERE conversation_id = ? ORDER BY seq",
                MESSAGE_ROW_MAPPER, conversationId);
    }

    /** 批量写入某条 assistant 回复的来源引用；空列表直接跳过 */
    public void insertCitations(String messageId, List<Citation> citations) {
        if (citations == null || citations.isEmpty()) {
            return;
        }
        jdbcTemplate.batchUpdate(
                "INSERT INTO t_citation(id, message_id, source_type, source_id, title, snippet, score) " +
                        "VALUES(?, ?, ?, ?, ?, ?, ?)",
                new BatchPreparedStatementSetter() {
                    @Override
                    public void setValues(PreparedStatement ps, int i) throws SQLException {
                        Citation c = citations.get(i);
                        ps.setString(1, newId());
                        ps.setString(2, messageId);
                        ps.setString(3, c.sourceType());
                        ps.setString(4, c.sourceId());
                        ps.setString(5, c.title());
                        ps.setString(6, c.snippet());
                        if (c.score() == null) {
                            ps.setNull(7, java.sql.Types.DOUBLE);
                        } else {
                            ps.setDouble(7, c.score());
                        }
                    }

                    @Override
                    public int getBatchSize() {
                        return citations.size();
                    }
                });
    }

    private static String newId() {
        return UUID.randomUUID().toString().replace("-", "");
    }

    /** 从 t_message 读出来的原始消息，role 为 user / assistant / tool */
    public record StoredMessage(String id, int seq, String role, String content) {
    }
}
