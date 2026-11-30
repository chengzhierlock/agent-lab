package com.agentlab.controller;

import com.agentlab.service.IngestionService;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.util.Map;
import java.util.UUID;

/**
 * 知识库管理接口：建库 + 上传文本。
 *
 * <p>对应 ragent 的 IngestionController，砍到最小。
 * 建库直接在这里用 JdbcTemplate——第一版不值得为一句 INSERT 单独抽 Service。</p>
 */
@RestController
@RequestMapping("/kb")
@RequiredArgsConstructor
public class KbController {

    private final IngestionService ingestionService;
    private final JdbcTemplate jdbcTemplate;

    /** 建一个知识库：POST /kb?name=xxx&description=yyy */
    @PostMapping
    public Map<String, String> createKb(@RequestParam String name,
                                        @RequestParam(required = false) String description) {
        String id = UUID.randomUUID().toString().replace("-", "");
        jdbcTemplate.update(
                "INSERT INTO t_kb(id, name, description) VALUES(?, ?, ?)",
                id, name, description);
        return Map.of("id", id);
    }

    /**
     * 上传一段文本到指定知识库：POST /kb/{kbId}/upload
     * body: {"docName":"退货政策.txt", "content":"..."}
     */
    @PostMapping("/{kbId}/upload")
    public Map<String, Object> upload(@PathVariable String kbId,
                                      @RequestBody Map<String, String> body) {
        String docName = body.get("docName");
        String content = body.get("content");
        int chunks = ingestionService.ingest(kbId, docName, content);
        return Map.of("kbId", kbId, "docName", docName, "chunks", chunks);
    }
}
