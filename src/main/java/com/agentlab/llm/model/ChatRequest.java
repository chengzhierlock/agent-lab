package com.agentlab.llm.model;

import java.util.ArrayList;
import java.util.List;

/**
 * 一次聊天请求：完整消息列表 + 少量生成参数。
 *
 * <p>对应 ragent 的 framework/convention/ChatRequest，作为"统一入参"传给不同厂商的实现。
 * 这里先保留 OpenAI 兼容协议最常用的三个字段，thinking / topP / topK / 工具调用等以后要用再加。</p>
 */
public class ChatRequest {

    /** 完整消息序列：system 设定规则 + user 提问（+ 历史 assistant 回复） */
    private final List<ChatMessage> messages = new ArrayList<>();

    /** 采样温度，越小越稳定；null 表示用模型默认值 */
    private Double temperature;

    /** 本次回答最多生成多少 token；null 表示用模型默认值 */
    private Integer maxTokens;

    public ChatRequest() {
    }

    public ChatRequest(List<ChatMessage> messages) {
        this.messages.addAll(messages);
    }

    public List<ChatMessage> getMessages() {
        return messages;
    }

    public Double getTemperature() {
        return temperature;
    }

    public void setTemperature(Double temperature) {
        this.temperature = temperature;
    }

    public Integer getMaxTokens() {
        return maxTokens;
    }

    public void setMaxTokens(Integer maxTokens) {
        this.maxTokens = maxTokens;
    }
}
