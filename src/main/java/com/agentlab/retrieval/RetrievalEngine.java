package com.agentlab.retrieval;

import com.agentlab.retrieval.channel.SearchChannel;
import com.agentlab.retrieval.model.RetrievedChunk;
import com.agentlab.retrieval.model.SearchChannelResult;
import com.agentlab.retrieval.model.SearchContext;
import com.agentlab.retrieval.postprocessor.SearchResultPostProcessor;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 检索引擎：跑通道 → 拍平结果 → 串后处理链。
 *
 * <p>对应 ragent 的 MultiChannelRetrievalEngine，但砍掉并行和超时降级——
 * 第一版只有一个通道，并行没有意义。等加第二路时，把这里的 for 循环换成
 * CompletableFuture 即可，接口和数据契约都不用动。</p>
 *
 * <p>关键设计：泛型集合注入。Spring 会把容器里所有 SearchChannel 实现自动装进 List，
 * 所有 SearchResultPostProcessor 实现装进另一个 List。以后新增一个通道类，
 * 只要加 @Component，引擎这里一行都不用改。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class RetrievalEngine {

    private final List<SearchChannel> channels;
    private final List<SearchResultPostProcessor> postProcessors;

    public List<RetrievedChunk> retrieve(SearchContext context) {
        long start = System.currentTimeMillis();

        // ① 跑所有启用的通道，每个通道独立 try-catch：一路挂了不影响其他路
        List<SearchChannelResult> results = new ArrayList<>();
        for (SearchChannel channel : channels) {
            if (!channel.isEnabled(context)) {
                log.info("通道跳过: {}", channel.getName());
                continue;
            }
            results.add(safeSearch(channel, context));
        }

        // ② 拍平：多路结果拼成一个 List（第一版只有一路，但结构已经为多路留好）
        List<RetrievedChunk> chunks = new ArrayList<>();
        for (SearchChannelResult result : results) {
            chunks.addAll(result.chunks());
        }

        // ③ 按 order 跑后处理链，前一个的输出是后一个的输入
        List<SearchResultPostProcessor> chain = new ArrayList<>(postProcessors);
        chain.sort(Comparator.comparingInt(SearchResultPostProcessor::getOrder));
        for (SearchResultPostProcessor processor : chain) {
            if (processor.isEnabled(context)) {
                chunks = processor.process(chunks, results, context);
            }
        }

        log.info("检索完成: query={}, channels={}, finalChunks={}, total={}ms",
                context.query(), results.size(), chunks.size(), System.currentTimeMillis() - start);
        return chunks;
    }

    /** 通道执行的安全壳：异常转成空结果，保证一条路失败不会拖垮整个检索 */
    private SearchChannelResult safeSearch(SearchChannel channel, SearchContext context) {
        long start = System.currentTimeMillis();
        try {
            return channel.search(context);
        } catch (Exception e) {
            long latency = System.currentTimeMillis() - start;
            log.error("通道执行失败，降级为空结果: channel={}, latency={}ms", channel.getName(), latency, e);
            return channel.emptyResult(latency);
        }
    }
}
