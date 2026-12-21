package com.agentlab.retrieval.model;

/**
 * 通道类型。第一版只实现 VECTOR，但枚举一次列全——
 * 让"未来会加这几路"这件事在代码里看得见，而不是以后改接口。
 */
public enum SearchChannelType {
    VECTOR,
    KEYWORD,
    GRAPH,
    WEB
}
