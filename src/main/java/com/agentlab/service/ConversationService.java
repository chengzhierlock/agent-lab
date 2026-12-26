package com.agentlab.service;

import com.agentlab.model.Citation;
import com.agentlab.repository.MessageRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.UUID;

/**
 * 会话与消息的读写编排（P1）。
 *
 * <p>会话是纯对话容器，不绑定知识库——检索范围由调用方在 P3 以 kbIds 传入，
 * 以后转 agent 时下沉为 kb_search 工具参数。这里只维护会话本身和按 seq 排序的消息。</p>
 *
 * <p><b>事务边界（生产关键）</b>：appendUserMessage / appendAssistantMessage 各自是独立的短事务。
 * P3 编排时必须「先存 user → 调 LLM（不在事务里）→ 再存 assistant + citations」，
 * 绝不能把几十秒的外部 HTTP 调用包进 @Transactional，否则会一直占着数据库连接。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ConversationService {

    private final JdbcTemplate jdbcTemplate;
    private final MessageRepository messageRepository;

    /** 新建会话，返回 32 位会话 ID；userId / workspaceId / title 均可为 null（预留给后期登录与工作区） */
    public String createConversation(String userId, String workspaceId, String title) {
        String id = newId();
        jdbcTemplate.update(
                "INSERT INTO t_conversation(id, user_id, workspace_id, title) VALUES(?, ?, ?, ?)",
                id, userId, workspaceId, title == null ? null : title.substring(0, Math.min(title.length(), 128)));
        log.info("会话已创建: conversationId={}", id);
        return id;
    }

    /** 会话是否存在且仍活跃，供上层校验 conversationId 归属 */
    public boolean exists(String conversationId) {
        if (!StringUtils.hasText(conversationId)) {
            return false;
        }
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM t_conversation WHERE id = ? AND status = 'active'",
                Integer.class, conversationId);
        return count != null && count > 0;
    }

    /** 存用户本轮问题（独立短事务），返回消息 ID */
    @Transactional(rollbackFor = Exception.class)
    public String appendUserMessage(String conversationId, String content) {
        return append(conversationId, "user", content, List.of());
    }

    /** 存 assistant 回复及其来源引用（独立短事务），返回消息 ID */
    @Transactional(rollbackFor = Exception.class)
    public String appendAssistantMessage(String conversationId, String content, List<Citation> citations) {
        return append(conversationId, "assistant", content, citations);
    }

    /** 按 seq 顺序读整个会话的历史消息，供 P2 裁剪 */
    public List<MessageRepository.StoredMessage> loadHistory(String conversationId) {
        return messageRepository.findByConversationId(conversationId);
    }

    private String append(String conversationId, String role, String content, List<Citation> citations) {
        if (!StringUtils.hasText(content)) {
            throw new IllegalArgumentException("消息内容不能为空");
        }
        // 顺手刷新会话更新时间；影响行数为 0 说明会话不存在或已关闭，整笔插入回滚
        int updated = jdbcTemplate.update(
                "UPDATE t_conversation SET update_time = CURRENT_TIMESTAMP WHERE id = ? AND status = 'active'",
                conversationId);
        if (updated == 0) {
            throw new IllegalArgumentException("会话不存在或已关闭: " + conversationId);
        }

        String messageId = newId();
        int seq = messageRepository.nextSeq(conversationId);
        messageRepository.insertMessage(messageId, conversationId, seq, role, content);
        messageRepository.insertCitations(messageId, citations);
        return messageId;
    }

    private static String newId() {
        return UUID.randomUUID().toString().replace("-", "");
    }
}
