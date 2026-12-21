package com.agentlab.retrieval.model;

import java.util.HashMap;
import java.util.Map;

/**
 * 检索结果的统一数据契约：跨层传递的"块"。
 *
 * <p>对应 ragent 的 RetrievedChunk（framework 模块）。它是内存临时对象，
 * 不入库——库里存的是 t_chunk 表的行，这里是检索出来后加了分数和来源的视图。</p>
 *
 * <p>用可变类而非 record：后处理链要改 score（融合算 RRF 分、重排改相关度分），
 * 每次 new 一个对象太啰嗦。这和 ragent 一致。</p>
 */
public class RetrievedChunk {

    private String chunkId;
    private String docId;
    private String kbId;
    private String content;

    /** 相关度分数。通道给的是原始分，融合后是 RRF 分，重排后是模型分 */
    private float score;

    /** 来源通道名（日志、归因用） */
    private String channel;

    /** 通道内原始名次，从 0 开始。RRF 融合要用——按名次而不是按分数合并 */
    private int rank;

    /** 元信息（文档名、切块序号等），后处理链可往里塞，不污染核心字段 */
    private final Map<String, Object> metadata = new HashMap<>();

    public String getChunkId() {
        return chunkId;
    }

    public void setChunkId(String chunkId) {
        this.chunkId = chunkId;
    }

    public String getDocId() {
        return docId;
    }

    public void setDocId(String docId) {
        this.docId = docId;
    }

    public String getKbId() {
        return kbId;
    }

    public void setKbId(String kbId) {
        this.kbId = kbId;
    }

    public String getContent() {
        return content;
    }

    public void setContent(String content) {
        this.content = content;
    }

    public float getScore() {
        return score;
    }

    public void setScore(float score) {
        this.score = score;
    }

    public String getChannel() {
        return channel;
    }

    public void setChannel(String channel) {
        this.channel = channel;
    }

    public int getRank() {
        return rank;
    }

    public void setRank(int rank) {
        this.rank = rank;
    }

    public Map<String, Object> getMetadata() {
        return metadata;
    }
}
