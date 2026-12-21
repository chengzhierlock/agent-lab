package com.agentlab.retrieval.model;

/**
 * 检索上下文：一次检索需要的所有输入和预算。
 *
 * <p>对应 ragent 的 SearchContext。用 record 是因为它只是"输入参数包"，
 * 建好后各阶段只读，不需要改。第一阶段字段少，后面加意图、scope、超时都往这里加，
 * 通道和后处理器的签名不用变——这正是把上下文做成独立对象的好处。</p>
 *
 * @param query         原始问题
 * @param queryVector   问题向量（embedding 后）
 * @param kbId          知识库 ID，限定检索范围
 * @param budget        三段预算
 */
public record SearchContext(String query,
                            float[] queryVector,
                            String kbId,
                            RetrievalBudget budget) {
}
