package com.agentlab.client;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 调外部 embedding 模型，把文本变成向量。
 *
 * <p>对应 ragent：infra-ai 的 AbstractOpenAIStyleEmbeddingClient。
 * 这里砍掉 provider 抽象 / 熔断 / 降级，只保留一条能跑通的 OpenAI 兼容 /embeddings 调用。</p>
 */
@Slf4j
@Component
public class EmbeddingClient {

    /** 必须和 schema.sql 的 vector(1536) 对齐 */
    private static final int EXPECTED_DIM = 1536;

    private final RestClient restClient;

    private final String baseUrl;
    private final String apiKey;
    private final String model;

    public EmbeddingClient(
            @Value("${model.embedding.url:}") String baseUrl,
            @Value("${model.embedding.api-key:}") String apiKey,
            @Value("${model.embedding.model:}") String model,
            @Value("${model.embedding.connect-timeout-ms:3000}") int connectTimeoutMs,
            @Value("${model.embedding.read-timeout-ms:60000}") int readTimeoutMs) {
        this.baseUrl = baseUrl;
        this.apiKey = apiKey;
        this.model = model;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(connectTimeoutMs);
        factory.setReadTimeout(readTimeoutMs);
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    /**
     * 把一批文本转成向量，返回顺序和入参 texts 一一对应。
     *
     * <p>请求体走 OpenAI 兼容协议：model / input / dimensions / encoding_format。
     * dimensions=1536 必须显式传——不传的话模型可能返回默认 1024 维，存不进 vector(1536)。</p>
     */
    public List<float[]> embed(List<String> texts) {
        if (texts == null || texts.isEmpty()) {
            return List.of();
        }
        if (!StringUtils.hasText(baseUrl) || !StringUtils.hasText(apiKey) || !StringUtils.hasText(model)) {
            throw new IllegalStateException(
                    "embedding 配置不完整：请检查 model.embedding.url/api-key/model，" +
                    "或通过环境变量 EMBEDDING_API_KEY 提供密钥");
        }

        String url = baseUrl.endsWith("/") ? baseUrl + "embeddings" : baseUrl + "/embeddings";

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("model", model);
        body.put("input", texts);
        body.put("dimensions", EXPECTED_DIM);
        body.put("encoding_format", "float");

        Map<?, ?> json = restClient.post()
                .uri(url)
                .contentType(MediaType.APPLICATION_JSON)
                .header("Authorization", "Bearer " + apiKey)
                .body(body)
                .retrieve()
                .body(Map.class);

        if (json == null || !(json.get("data") instanceof List<?> data)) {
            throw new IllegalStateException("embedding 响应缺少 data 数组: " + json);
        }

        // 用 index 回填而不是直接按顺序 add——OpenAI 协议保证 index 对应 input 顺序，更稳
        List<float[]> result = new ArrayList<>(Collections.nCopies(texts.size(), null));
        for (Object item : data) {
            if (!(item instanceof Map<?, ?> one)) {
                continue;
            }
            int index = one.get("index") instanceof Number n ? n.intValue() : 0;
            if (!(one.get("embedding") instanceof List<?> arr)) {
                throw new IllegalStateException("embedding 响应缺少 embedding 字段: " + one);
            }
            float[] vector = new float[arr.size()];
            for (int i = 0; i < arr.size(); i++) {
                vector[i] = ((Number) arr.get(i)).floatValue();
            }
            if (vector.length != EXPECTED_DIM) {
                throw new IllegalStateException(
                        "embedding 维度不符：期望 " + EXPECTED_DIM + "，实际 " + vector.length);
            }
            if (index < 0 || index >= result.size()) {
                throw new IllegalStateException("embedding 响应 index 越界: " + index);
            }
            result.set(index, vector);
        }

        for (int i = 0; i < result.size(); i++) {
            if (result.get(i) == null) {
                throw new IllegalStateException("embedding 响应缺少第 " + i + " 条文本的向量");
            }
        }
        log.info("embedding 完成: {} 条文本，每条 {} 维", result.size(), EXPECTED_DIM);
        return result;
    }
}
