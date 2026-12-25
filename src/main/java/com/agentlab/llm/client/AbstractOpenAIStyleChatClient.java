package com.agentlab.llm.client;

import com.agentlab.llm.config.ChatModelProperties;
import com.agentlab.llm.model.ChatMessage;
import com.agentlab.llm.model.ChatRequest;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * OpenAI 兼容协议的聊天客户端抽象基类（模板方法模式）。
 *
 * <p>对应 ragent 的 infra-ai/.../chat/AbstractOpenAIStyleChatClient。核心思想：
 * 把所有 OpenAI 兼容厂商都一样的流程（拼请求体 → 鉴权 → 发请求 → 解析 content）
 * 写成 final 模板方法 doChat()，子类只通过两个钩子补差异：
 * <ul>
 *   <li>{@link #provider()} —— 声明自己是哪个厂商（必须实现，用来到配置里认领 url/key）</li>
 *   <li>{@link #customizeRequestBody(Map, ChatRequest)} —— 厂商特有的请求字段（默认空，按需覆写）</li>
 * </ul>
 * 这就是"公共代码在基类、差异交给子类"，加新厂商时不用重写协议流程。</p>
 *
 * <p>相比 ragent 砍掉的：OkHttp / Gson 换成项目现成的 RestClient + Map，
 * 熔断 / 降级 / 流式 / 思考内容解析都先不做，把同步链路跑通为主。</p>
 */
@Slf4j
public abstract class AbstractOpenAIStyleChatClient implements ChatClient {

    private final RestClient restClient;

    /** 配置对象由 Spring 构造器注入（就是之前搭的 ChatModelProperties） */
    protected final ChatModelProperties props;

    /**
     * 构造器注入而非字段注入：字段初始化器执行时 @Autowired 还没注入，读不到超时配置。
     * 参数进来时 props 已填好值，可以直接用它构建带超时的 RestClient。
     */
    protected AbstractOpenAIStyleChatClient(ChatModelProperties props) {
        this.props = props;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(props.getTimeout().getConnectMs());
        factory.setReadTimeout(props.getTimeout().getReadMs());
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    // ==================== 子类钩子 ====================

    /**
     * 厂商特有字段：默认什么都不加。
     * 子类如果自家协议要多塞字段（比如 enable_thinking），覆写这个方法往 body 里 put 即可。
     */
    protected void customizeRequestBody(Map<String, Object> body, ChatRequest request) {
        // 默认空实现
    }

    // ==================== 模板方法 ====================

    /** 同步聊天的完整流程，写死在这里，子类不重写 */
    @Override
    public final String chat(ChatRequest request) {
        ChatModelProperties.Provider providerCfg = resolveProvider();
        String model = resolveModel();
        String url = appendPath(providerCfg.getBaseUrl(), "/chat/completions");

        Map<String, Object> body = buildRequestBody(request, model);

        Map<?, ?> json = restClient.post()
                .uri(url)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + providerCfg.getApiKey())
                .body(body)
                .retrieve()
                .body(Map.class);

        String content = extractContent(json);
        log.info("chat 完成: provider={}, model={}, 回复 {} 字", provider(), model, content.length());
        return content;
    }

    // ==================== 内部步骤 ====================

    /** 按 provider() 到配置里认领连接信息（url / key） */
    private ChatModelProperties.Provider resolveProvider() {
        String key = provider();
        ChatModelProperties.Provider cfg = props.getProviders().get(key);
        if (cfg == null || !StringUtils.hasText(cfg.getBaseUrl()) || !StringUtils.hasText(cfg.getApiKey())) {
            throw new IllegalStateException(
                    "chat 配置不完整：model.chat.providers." + key + " 的 base-url/api-key 未配好，" +
                    "请检查 application.yml 或环境变量");
        }
        return cfg;
    }

    /** 从候选列表里找属于本厂商的第一个模型（单候选直调阶段，取第一个就够） */
    private String resolveModel() {
        return props.getActiveCandidates().stream()
                .filter(c -> provider().equals(c.getProvider()))
                .map(ChatModelProperties.Candidate::getModel)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException(
                        "active-candidates 里没有 provider=" + provider() + " 的候选模型"));
    }

    /** 拼 OpenAI 兼容请求体：公共字段 + 子类补字段 */
    private Map<String, Object> buildRequestBody(ChatRequest request, String model) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("messages", buildMessages(request));

        if (request.getTemperature() != null) {
            body.put("temperature", request.getTemperature());
        }
        if (request.getMaxTokens() != null) {
            body.put("max_tokens", request.getMaxTokens());
        }

        customizeRequestBody(body, request);  // 钩子：厂商特有字段在这里塞
        return body;
    }

    /** 把 ChatMessage 列表转成 OpenAI 的 messages 数组 */
    private List<Map<String, String>> buildMessages(ChatRequest request) {
        List<Map<String, String>> messages = new ArrayList<>();
        for (ChatMessage m : request.getMessages()) {
            Map<String, String> one = new LinkedHashMap<>();
            one.put("role", toOpenAiRole(m.getRole()));
            one.put("content", m.getContent());
            messages.add(one);
        }
        return messages;
    }

    /** 枚举 Role 转协议里的字符串 */
    private String toOpenAiRole(ChatMessage.Role role) {
        return switch (role) {
            case SYSTEM -> "system";
            case USER -> "user";
            case ASSISTANT -> "assistant";
        };
    }

    /** 基址拼路径，顺便处理结尾斜杠，避免拼出 //chat/completions */
    private String appendPath(String baseUrl, String path) {
        String base = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        return base + path;
    }

    /** 从响应里抠出 choices[0].message.content */
    private String extractContent(Map<?, ?> json) {
        if (json == null || !(json.get("choices") instanceof List<?> choices) || choices.isEmpty()) {
            throw new IllegalStateException("chat 响应缺少 choices 数组: " + json);
        }
        if (!(choices.get(0) instanceof Map<?, ?> choice) || !(choice.get("message") instanceof Map<?, ?> message)) {
            throw new IllegalStateException("chat 响应 choices[0].message 结构异常: " + choices.get(0));
        }
        if (!(message.get("content") instanceof String content) || content.isBlank()) {
            throw new IllegalStateException("chat 响应 message.content 为空: " + message);
        }
        return content;
    }
}
