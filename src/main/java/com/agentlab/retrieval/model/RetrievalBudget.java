package com.agentlab.retrieval.model;

/**
 * 检索漏斗的三段预算。
 *
 * <p>照搬 ragent 的 RetrievalBudget 设计（但代码自己写）：一个 int topK 同时当
 * "每路召回多少 / 送重排多少 / 进 LLM 多少"三种含义，改一处误动三处。
 * 这里一次算好三段，各阶段只读自己的那段。</p>
 *
 * <ul>
 *   <li>recallBudget  — 每通道 fan-out 基数，想大、保召回</li>
 *   <li>candidateLimit — 融合后送重排的候选池上限，成本天花板（第二阶段才用）</li>
 *   <li>contextTopK — 最终进 LLM 的条数，想小而精</li>
 * </ul>
 *
 * @param recallBudget   每通道召回条数
 * @param candidateLimit 融合后候选池上限
 * @param contextTopK    最终进上下文的条数
 */
public record RetrievalBudget(int recallBudget, int candidateLimit, int contextTopK) {

    /** 三段同值：第一版只有一个通道、没有重排时用，避免为三个数字纠结 */
    public static RetrievalBudget uniform(int k) {
        return new RetrievalBudget(k, k, k);
    }

    public RetrievalBudget {
        if (recallBudget <= 0 || candidateLimit <= 0 || contextTopK <= 0) {
            throw new IllegalArgumentException("检索预算必须都是正整数");
        }
        if (candidateLimit < contextTopK || recallBudget < contextTopK) {
            throw new IllegalArgumentException(
                    "预算必须单调收窄：recallBudget >= contextTopK 且 candidateLimit >= contextTopK");
        }
    }
}
