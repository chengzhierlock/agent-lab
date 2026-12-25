package com.agentlab.llm.client;

import com.agentlab.llm.config.ChatModelProperties;
import org.springframework.stereotype.Component;

/**
 * DeepSeek 厂商实现：协议流程全在基类里，这里只做两件事。
 *
 * <p>① 声明 provider()="deepseek" —— 基类拿这个 key 去配置的 providers 里认领 url/key；
 * ② （可选）覆写 customizeRequestBody 补 DeepSeek 特有字段 —— 目前 DeepSeek 走标准 OpenAI 协议，
 *    不需要额外字段，所以这里什么都不用做。</p>
 *
 * <p>这就是模板方法的好处：加一个厂商，绝大多数情况只写一个这么小的类。</p>
 */
@Component
public class DeepSeekChatClient extends AbstractOpenAIStyleChatClient {

    public DeepSeekChatClient(ChatModelProperties props) {
        super(props);
    }

    @Override
    public String provider() {
        return "deepseek";
    }
}
