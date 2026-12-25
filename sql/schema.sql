-- agent-lab 建表脚本
-- 复用 ragent 的 PG + pgvector 方案
-- 建库：CREATE DATABASE agent_lab;
-- 装扩展：CREATE EXTENSION IF NOT EXISTS vector;   （必须在建 t_chunk 之前执行）
--
-- 分层大方向（知识侧 / 工作区侧 / 会话侧 / 执行溯源侧）：
--   知识侧     t_kb → t_document → t_chunk     静态知识，与会话无关（已有三张，保持不变）
--   工作区侧   t_workspace + t_workspace_kb    资源容器，决定工作区可用哪些知识库
--   会话侧     t_conversation → t_message      纯对话容器，不绑定知识库
--   执行溯源侧 t_tool_call / t_citation        挂在消息下，记录调用轨迹与回答依据
--
-- 关键设计：
--   1. 会话不挂 kb_id：知识库是 agent 可调用的能力，检索时在 kb_search 的 arguments.kbIds 里按需指定
--   2. t_citation.source_type + source_id 为多态关联（kb_chunk / web / tool_result），不建外键
--   3. t_message.seq 保证会话内严格顺序，role 预留 tool，供 agent 阶段回传工具结果

-- 知识库：一行一个库
CREATE TABLE IF NOT EXISTS t_kb (
    id          VARCHAR(32) PRIMARY KEY,
    name        VARCHAR(128) NOT NULL,
    description TEXT, 
    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 文档：一行一个上传的文件
CREATE TABLE IF NOT EXISTS t_document (
    id          VARCHAR(32) PRIMARY KEY,
    kb_id       VARCHAR(32) NOT NULL,
    doc_name    VARCHAR(256) NOT NULL,
    chunk_count INT NOT NULL DEFAULT 0,
    status      VARCHAR(16) NOT NULL DEFAULT 'pending',
    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_doc_kb ON t_document (kb_id);

-- 向量块：一行一个切块，正文 + 向量同表（ragent 是 chunk 表和 vector 表分开，最小版合并）
CREATE TABLE IF NOT EXISTS t_chunk (
    id          VARCHAR(32) PRIMARY KEY,
    kb_id       VARCHAR(32) NOT NULL,
    doc_id      VARCHAR(32) NOT NULL,
    chunk_index INT NOT NULL,
    content     TEXT NOT NULL,
    embedding   vector(1536),
    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_chunk_doc ON t_chunk (doc_id);
CREATE INDEX IF NOT EXISTS idx_chunk_kb ON t_chunk (kb_id);
-- 余弦相似度索引（对应 ragent 的 1 - (embedding <=> ?::vector) 查询）
CREATE INDEX IF NOT EXISTS idx_chunk_embedding ON t_chunk USING hnsw (embedding vector_cosine_ops);

-- ============================================================
-- 工作区侧：资源容器（类似 agent 产品的工作区/项目），不是知识库本身
-- ============================================================

-- 工作区：决定这个空间里能访问哪些知识库、工具
CREATE TABLE IF NOT EXISTS t_workspace (
    id          VARCHAR(32) PRIMARY KEY,
    user_id     VARCHAR(64),
    name        VARCHAR(128) NOT NULL,
    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_workspace_user ON t_workspace (user_id);

-- 工作区与知识库的多对多绑定：一个工作区可挂多个库，一个库可被多个工作区复用
CREATE TABLE IF NOT EXISTS t_workspace_kb (
    workspace_id VARCHAR(32) NOT NULL,
    kb_id        VARCHAR(32) NOT NULL,
    create_time  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (workspace_id, kb_id)
);
CREATE INDEX IF NOT EXISTS idx_workspace_kb_kb ON t_workspace_kb (kb_id);

-- ============================================================
-- 会话侧：纯对话容器，不绑定任何知识库
-- ============================================================

CREATE TABLE IF NOT EXISTS t_conversation (
    id           VARCHAR(32) PRIMARY KEY,
    user_id      VARCHAR(64),              -- 归属，后期接登录
    workspace_id VARCHAR(32),              -- 可选：归属工作区，非知识库
    agent_id     VARCHAR(64),              -- 可选：后期多 agent 时区分
    title        VARCHAR(128),
    status       VARCHAR(16) NOT NULL DEFAULT 'active',
    create_time  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    update_time  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_conversation_user ON t_conversation (user_id, update_time);
CREATE INDEX IF NOT EXISTS idx_conversation_workspace ON t_conversation (workspace_id);

-- 会话内消息：seq 保证严格顺序，role 与 OpenAI/agent 协议对齐
CREATE TABLE IF NOT EXISTS t_message (
    id              VARCHAR(32) PRIMARY KEY,
    conversation_id VARCHAR(32) NOT NULL,
    seq             INT NOT NULL,          -- 会话内递增序号，1, 2, 3 ...
    role            VARCHAR(16) NOT NULL,  -- system / user / assistant / tool
    content         TEXT,                  -- role=tool 时可为 null
    tool_call_id    VARCHAR(64),           -- role=tool 时关联发起的调用
    tool_calls      JSONB,                 -- role=assistant 发起工具调用的请求
    metadata        JSONB,                 -- 模型名、token 用量、附件等
    create_time     TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (conversation_id, seq)
);
CREATE INDEX IF NOT EXISTS idx_message_conv ON t_message (conversation_id, seq);

-- ============================================================
-- 执行溯源侧：均挂在 t_message 下，与知识库无硬外键
-- ============================================================

-- 工具调用记录：kb_search 只是其中一种 tool
CREATE TABLE IF NOT EXISTS t_tool_call (
    id              VARCHAR(32) PRIMARY KEY,
    conversation_id VARCHAR(32) NOT NULL,
    message_id      VARCHAR(32),           -- 发起该调用的消息；用户消息直接触发检索时可为空
    tool_name       VARCHAR(64) NOT NULL,  -- kb_search / web_search / sql_query ...
    arguments       JSONB NOT NULL,        -- 如 {"kbIds":["kb_1"],"query":"..."}
    result          JSONB,                 -- 工具返回内容
    status          VARCHAR(16) NOT NULL,  -- pending / success / failed
    latency_ms      INT,
    error_msg       TEXT,
    create_time     TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_toolcall_conv ON t_tool_call (conversation_id, create_time);
CREATE INDEX IF NOT EXISTS idx_toolcall_message ON t_tool_call (message_id);

-- 来源引用：多态关联，不写死 chunk
CREATE TABLE IF NOT EXISTS t_citation (
    id          VARCHAR(32) PRIMARY KEY,
    message_id  VARCHAR(32) NOT NULL,
    source_type VARCHAR(32) NOT NULL,      -- kb_chunk / web / tool_result
    source_id   VARCHAR(64),               -- chunkId / url / toolCallId
    title       VARCHAR(256),
    snippet     TEXT,
    score       DOUBLE PRECISION,
    create_time TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_citation_message ON t_citation (message_id);
