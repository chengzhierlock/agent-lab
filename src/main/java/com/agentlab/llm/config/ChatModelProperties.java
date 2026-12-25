package com.agentlab.llm.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * chat 模型配置：把 application.yml 的 model.chat 绑定成 Java 对象。
 *
 * <p>对应 ragent 的三层结构（tiers / candidates / providers）的简化版：
 * <ul>
 *   <li>{@link Candidate} = 模型候选，描述"调谁"（id + 用哪个 provider + 具体 model）；
 *       active-candidates 的顺序即未来的降级顺序。</li>
 *   <li>{@link Provider} = 厂商连接信息，描述"怎么连"（base-url + api-key），
 *       与模型解耦，多个模型可共用一个 provider。</li>
 * </ul>
 * 当前只有一个 DeepSeek 候选；路由层按既定方案先直调它，遍历降级以后再补。</p>
 */
@ConfigurationProperties(prefix = "model.chat")
public class ChatModelProperties {

    /** 有序候选列表，顺序即降级顺序；当前只有一个元素 */
    private final List<Candidate> activeCandidates = new ArrayList<>();

    /** provider 名 -> 连接信息 */
    private final Map<String, Provider> providers = new LinkedHashMap<>();

    /** HTTP 超时：当前单候选直调，超时即中断，不做降级 */
    private final Timeout timeout = new Timeout();

    /** 上下文组装预算，供 P2 ContextAssembler / P3 ChatService 消费 */
    private final Context context = new Context();

    public List<Candidate> getActiveCandidates() {
        return activeCandidates;
    }

    public Map<String, Provider> getProviders() {
        return providers;
    }

    public Timeout getTimeout() {
        return timeout;
    }

    public Context getContext() {
        return context;
    }

    /** 一个模型候选：调哪个厂商的哪个模型 */
    public static class Candidate {
        private String id;
        private String provider;
        private String model;

        public String getId() {
            return id;
        }

        public void setId(String id) {
            this.id = id;
        }

        public String getProvider() {
            return provider;
        }

        public void setProvider(String provider) {
            this.provider = provider;
        }

        public String getModel() {
            return model;
        }

        public void setModel(String model) {
            this.model = model;
        }
    }

    /** 一个厂商的连接信息：基址 + 密钥 */
    public static class Provider {
        private String baseUrl;
        private String apiKey;

        public String getBaseUrl() {
            return baseUrl;
        }

        public void setBaseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
        }

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }
    }

    /** HTTP 连接与读取超时（毫秒） */
    public static class Timeout {
        private int connectMs = 3000;
        private int readMs = 60000;

        public int getConnectMs() {
            return connectMs;
        }

        public void setConnectMs(int connectMs) {
            this.connectMs = connectMs;
        }

        public int getReadMs() {
            return readMs;
        }

        public void setReadMs(int readMs) {
            this.readMs = readMs;
        }
    }

    /** 上下文预算：控制历史轮数、检索块数量与注入字符数，防止超模型窗口 */
    public static class Context {
        private String systemTemplate = "根据以下资料回答问题，资料未提及的内容不要编造：\n{context}";
        private int maxHistoryRounds = 10;
        private int maxContextChars = 8000;
        private int maxRecallChunks = 5;
        private int maxQuestionChars = 2000;

        public String getSystemTemplate() {
            return systemTemplate;
        }

        public void setSystemTemplate(String systemTemplate) {
            this.systemTemplate = systemTemplate;
        }

        public int getMaxHistoryRounds() {
            return maxHistoryRounds;
        }

        public void setMaxHistoryRounds(int maxHistoryRounds) {
            this.maxHistoryRounds = maxHistoryRounds;
        }

        public int getMaxContextChars() {
            return maxContextChars;
        }

        public void setMaxContextChars(int maxContextChars) {
            this.maxContextChars = maxContextChars;
        }

        public int getMaxRecallChunks() {
            return maxRecallChunks;
        }

        public void setMaxRecallChunks(int maxRecallChunks) {
            this.maxRecallChunks = maxRecallChunks;
        }

        public int getMaxQuestionChars() {
            return maxQuestionChars;
        }

        public void setMaxQuestionChars(int maxQuestionChars) {
            this.maxQuestionChars = maxQuestionChars;
        }
    }
}
