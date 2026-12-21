package com.agentlab.controller;

import com.agentlab.service.FileParserService;
import com.agentlab.service.IngestionService;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;

/**
 * 知识库管理接口：建库 + 上传文本 + 上传文件。
 *
 * <p>对应 ragent 的 IngestionController，砍到最小。
 * 建库直接在这里用 JdbcTemplate——第一版不值得为一句 INSERT 单独抽 Service。</p>
 */
@RestController
@RequestMapping("/kb")
@RequiredArgsConstructor
public class KbController {

    private final IngestionService ingestionService;
    private final FileParserService fileParserService;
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
     * 上传一段纯文本到指定知识库：POST /kb/{kbId}/upload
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

    /**
     * 上传文件：POST /kb/{kbId}/upload-file，multipart/form-data，字段名 file。
     * 后端按字节探测类型 → 抽纯文本 → 接同一条切块入库链。
     */
    @PostMapping("/{kbId}/upload-file")
    public Map<String, Object> uploadFile(@PathVariable String kbId,
                                          @RequestPart("file") MultipartFile file) throws IOException {
        FileParserService.ParsedFile parsed = fileParserService.parse(file.getBytes(), file.getOriginalFilename());
        int chunks = ingestionService.ingest(kbId, parsed.docName(), parsed.text());
        return Map.of("kbId", kbId, "docName", parsed.docName(),
                "mimeType", parsed.mimeType(), "chunks", chunks);
    }

    /**
     * 把上传相关的异常翻译成 400 + 可读消息，前端 api.js 才能显示原因。
     * 数据库异常保持 500 —— 那是系统问题，不该伪装成用户输入错误。
     */
    @ExceptionHandler({IllegalArgumentException.class, MaxUploadSizeExceededException.class})
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    public Map<String, String> badRequest(Exception e) {
        String message = e instanceof MaxUploadSizeExceededException
                ? "文件超过大小上限（单文件 20MB）"
                : e.getMessage();
        return Map.of("message", message == null ? "请求参数有误" : message);
    }

    @ExceptionHandler(DataAccessException.class)
    @ResponseStatus(HttpStatus.INTERNAL_SERVER_ERROR)
    public Map<String, String> dataError(DataAccessException e) {
        return Map.of("message", "数据库操作失败：" + e.getMessage());
    }
}
