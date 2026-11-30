-- agent-lab 最小建表脚本
-- 复用 ragent 的 PG + pgvector 方案，字段砍到最小，只留 RAG 闭环必需的三张表
-- 建库：CREATE DATABASE agent_lab;
-- 装扩展：CREATE EXTENSION IF NOT EXISTS vector;   （必须在建 t_chunk 之前执行）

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
