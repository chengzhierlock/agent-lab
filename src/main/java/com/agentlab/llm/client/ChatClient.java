package com.agentlab.llm.client;

import com.agentlab.llm.model.ChatRequest;

/**
 * 聊天客户端接口：定义所有厂商实现都要遵守的契约。
 *
 * <p>对应 ragent 的 infra-ai/.../chat/ChatClient。当前只保留同步 chat 一个方法——
 * 先把"拼上下文 → 调模型 → 拿回复"这条同步链路跑通；ragent 的 streamChat 流式方法等以后有需要再加。</p>
 *
 * <p>接口在这里的作用：上层（路由层）只认这个接口，不关心背后是 DeepSeek 还是百炼，
 * 换厂商不用改上层代码——这就是"面向接口编程"。</p>
 */
public interface ChatClient {

    /** 厂商标识，对应配置里 providers 的 key，比如 deepseek */
    String provider();

    /**
     * 同步聊天：发完整请求，等完整回复返回。
     *
     * @param request 统一请求对象（消息列表 + 生成参数）
     * @return 模型回复的文本
     */
    String chat(ChatRequest request);
}
