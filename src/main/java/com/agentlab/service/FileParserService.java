package com.agentlab.service;

import lombok.extern.slf4j.Slf4j;
import org.apache.tika.Tika;
import org.springframework.stereotype.Service;

import java.io.ByteArrayInputStream;
import java.util.Locale;
import java.util.Set;

/**
 * 文件解析：文件字节 → 纯文本 String。
 *
 * <p>"按字节探测 + 白名单 + 显式失败"三原则、
 * 解析档位和 Block 中间层——那些是为表格 / 代码 / 图片分别切块服务的，
 * 本项目只处理纯文本，解析产物直接交给 {@link IngestionService#ingest}。</p>
 *
 * <p>Tika 是全项目唯一的 MIME 权威源：扩展名可伪造，字节里的魔数骗不了人。</p>
 */
@Slf4j
@Service
public class FileParserService {

    private static final Tika TIKA = new Tika();

    /** 白名单：扩展名和探测出的 MIME 都必须在允许范围内，避免 .exe 改后缀蒙混过关 */
    private static final Set<String> ALLOWED_EXTENSIONS = Set.of("txt", "md", "markdown", "pdf");

    /** 单文件解析出的文本上限：太多块会让一次 embedding 请求超限 */
    private static final int MAX_PARSED_CHARS = 200_000;

    /** 解析产物：文件名、探测出的 MIME、纯文本，三者一起交给调用方 */
    public record ParsedFile(String docName, String mimeType, String text) {
    }

    /**
     * 把上传的文件字节解析成纯文本。
     *
     * @throws IllegalArgumentException 空文件 / 类型不支持 / 解析失败 / 没抽到文本
     */
    public ParsedFile parse(byte[] bytes, String fileName) {
        // ① 空字节：图片没有"空文本"的合理状态，文本也没有
        if (bytes == null || bytes.length == 0) {
            throw new IllegalArgumentException("文件为空，无可解析内容");
        }
        String safeName = fileName == null || fileName.isBlank() ? "unnamed" : fileName;

        // ② 按字节探测真实 MIME，文件名只作辅助（.md 这类纯文本靠名字兜底）
        String mimeType = TIKA.detect(bytes, safeName);
        if (mimeType == null || mimeType.isBlank()) {
            throw new IllegalArgumentException("无法识别文件类型：" + safeName);
        }

        // ③ 双重白名单：MIME 和扩展名必须同时合规
        String extension = extensionOf(safeName);
        if (!isAllowedMime(mimeType)) {
            throw new IllegalArgumentException(
                    "不支持的文件类型：" + mimeType + "（当前仅支持 txt / md / markdown / pdf）");
        }
        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new IllegalArgumentException(
                    "不支持的文件扩展名：." + extension + "（当前仅支持 txt / md / markdown / pdf）");
        }

        // ④ 抽取纯文本：Tika 内部按 MIME 分发到对应 parser，产物是纯 String
        String text;
        try (ByteArrayInputStream input = new ByteArrayInputStream(bytes)) {
            text = TIKA.parseToString(input);
        } catch (Exception e) {
            log.error("文件解析失败: name={}, mime={}", safeName, mimeType, e);
            throw new IllegalArgumentException("文件解析失败：" + e.getMessage());
        }

        // ⑤ 边界：扫描版 PDF 没有文字层，Tika 会解析出空串——显式报错而不是入库空块
        if (text == null || text.isBlank()) {
            throw new IllegalArgumentException("未能从文件中提取到文本（扫描版 PDF 需要 OCR，当前版本暂不支持）");
        }
        if (text.length() > MAX_PARSED_CHARS) {
            throw new IllegalArgumentException(
                    "解析出的文本过长（" + text.length() + " 字），请先拆分文件再上传");
        }

        log.info("文件解析完成: name={}, mime={}, chars={}", safeName, mimeType, text.length());
        return new ParsedFile(safeName, mimeType, text);
    }

    /** 允许纯文本类（text/*）和 PDF；具体格式由扩展名白名单再收一道 */
    private static boolean isAllowedMime(String mimeType) {
        String mime = mimeType.toLowerCase(Locale.ROOT);
        return mime.startsWith("text/") || mime.equals("application/pdf");
    }

    private static String extensionOf(String fileName) {
        int dot = fileName.lastIndexOf('.');
        return dot < 0 || dot == fileName.length() - 1
                ? ""
                : fileName.substring(dot + 1).toLowerCase(Locale.ROOT);
    }
}
