package com.agentlab.service;

import com.agentlab.model.Citation;
import com.agentlab.repository.MessageRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/** P1 真实数据库往返验证：跑在 agent_lab 上，测试结束自动回滚，不留脏数据。 */
@SpringBootTest
class ConversationServiceTest {

    @Autowired
    private ConversationService conversationService;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @Transactional
    void 会话创建消息追加与引用写入() {
        String convId = conversationService.createConversation("u_test", "ws_test", "P1 往返测试");
        assertTrue(conversationService.exists(convId));
        assertFalse(conversationService.exists("not_exist_conversation"));

        String userMsgId = conversationService.appendUserMessage(convId, "怎么配置超时？");
        String assistantMsgId = conversationService.appendAssistantMessage(convId, "在 yml 里配 connect-ms。",
                List.of(new Citation("kb_chunk", "chunk_07", "配置说明", "connect-ms: 3000", 0.92)));
        assertNotEquals(userMsgId, assistantMsgId);

        List<MessageRepository.StoredMessage> history = conversationService.loadHistory(convId);
        assertEquals(2, history.size());
        assertEquals(1, history.get(0).seq());
        assertEquals("user", history.get(0).role());
        assertEquals("怎么配置超时？", history.get(0).content());
        assertEquals(2, history.get(1).seq());
        assertEquals("assistant", history.get(1).role());
        assertEquals("在 yml 里配 connect-ms。", history.get(1).content());

        Integer citationCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM t_citation WHERE message_id = ?", Integer.class, assistantMsgId);
        assertEquals(1, citationCount);
    }

    @Test
    void 不存在的会话拒绝追加消息() {
        assertThrows(IllegalArgumentException.class,
                () -> conversationService.appendUserMessage("not_exist_conversation", "hello"));
    }
}
