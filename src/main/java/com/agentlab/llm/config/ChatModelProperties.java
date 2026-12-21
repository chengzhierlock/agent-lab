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

    public List<Candidate> getActiveCandidates() {
        return activeCandidates;
    }

    public Map<String, Provider> getProviders() {
        return providers;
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
}
