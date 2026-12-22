package com.agentlab.llm.model;

/**
 * 对话里的一条消息：角色 + 文本内容。
 *
 * <p>对应 ragent 的 framework/convention/ChatMessage。ragent 那份还带思考内容、来源引用、
 * 消息状态等 RAG 专属字段；我们这里只留"角色 + 内容"这个最小骨架，够 OpenAI 兼容协议用。</p>
 */
public class ChatMessage {

    /** 消息角色：对应 OpenAI 协议里的 system / user / assistant */
    public enum Role {
        SYSTEM, USER, ASSISTANT
    }

    private final Role role;
    private final String content;

    public ChatMessage(Role role, String content) {
        this.role = role;
        this.content = content;
    }

    /** 三个静态工厂，写起来比 new ChatMessage(Role.USER, "...") 顺手 */
    public static ChatMessage system(String content) {
        return new ChatMessage(Role.SYSTEM, content);
    }

    public static ChatMessage user(String content) {
        return new ChatMessage(Role.USER, content);
    }

    public static ChatMessage assistant(String content) {
        return new ChatMessage(Role.ASSISTANT, content);
    }

    public Role getRole() {
        return role;
    }

    public String getContent() {
        return content;
    }
}
