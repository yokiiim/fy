package com.fy.course.controller;

import com.fy.common.context.UserContext;
import com.fy.course.entity.CourseCatalogue;
import com.fy.course.service.CourseCatalogueService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.File;
import java.io.IOException;
import java.io.OutputStream;
import java.io.RandomAccessFile;

/**
 * 课程视频播放接口（路径 /api/course/video/**）
 * 按小节 ID 定位视频，先校验播放资格（免费试看 / 已购买），再流式返回。
 * 支持 HTTP Range 请求（206），使浏览器 video 标签能拖动进度条、断点续播。
 * 前端用法：video.src = "/api/course/video/" + 小节ID + "?token=" + JWT
 * （video 标签无法自定义请求头，AuthInterceptor 兼容从 token 查询参数解析）
 */
@RestController
@RequestMapping("/api/course/video")
public class VideoController {

    /** 视频根目录，来自 application.yml 的 fy.video.dir */
    @Value("${fy.video.dir:./videos}")
    private String videoDir;

    @Autowired
    private CourseCatalogueService catalogueService;

    @GetMapping("/{sectionId}")
    public void play(@PathVariable Long sectionId,
                     HttpServletRequest request,
                     HttpServletResponse response) throws IOException {
        // 鉴权：免费试看 或 已购买，返回该小节（含 media_url）
        // 当前登录用户由 AuthInterceptor 从 token 解析，游客为 null
        CourseCatalogue section = catalogueService.checkPlayable(sectionId, UserContext.getUser());
        String filename = section.getMediaUrl();
        if (filename == null || filename.isEmpty()) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND, "该小节没有视频");
            return;
        }

        File root = new File(videoDir).getCanonicalFile();
        File file = new File(root, filename).getCanonicalFile();

        // 防路径穿越 + 校验文件存在
        if (!file.getPath().startsWith(root.getPath() + File.separator) || !file.isFile()) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND, "视频文件不存在");
            return;
        }

        long fileLength = file.length();
        response.setContentType(contentType(filename));
        response.setHeader("Accept-Ranges", "bytes");

        String range = request.getHeader("Range");
        if (range == null) {
            // 无 Range：返回整个文件（200）
            response.setStatus(HttpServletResponse.SC_OK);
            response.setContentLengthLong(fileLength);
            writeRange(file, response.getOutputStream(), 0, fileLength - 1);
        } else {
            // 有 Range：返回指定片段（206）
            long[] r = parseRange(range, fileLength);
            long start = r[0];
            long end = r[1];
            long length = end - start + 1;
            response.setStatus(HttpServletResponse.SC_PARTIAL_CONTENT);
            response.setHeader("Content-Range", "bytes " + start + "-" + end + "/" + fileLength);
            response.setContentLengthLong(length);
            writeRange(file, response.getOutputStream(), start, end);
        }
    }

    /**
     * 从文件读取 [start, end] 字节写入输出流
     */
    private void writeRange(File file, OutputStream out, long start, long end) throws IOException {
        try (RandomAccessFile raf = new RandomAccessFile(file, "r")) {
            raf.seek(start);
            byte[] buffer = new byte[8192];
            long remaining = end - start + 1;
            int read;
            while (remaining > 0
                    && (read = raf.read(buffer, 0, (int) Math.min(buffer.length, remaining))) != -1) {
                out.write(buffer, 0, read);
                remaining -= read;
            }
            out.flush();
        }
    }

    /**
     * 解析 Range 头，支持 bytes=start-end / bytes=start- / bytes=-suffix 三种写法
     */
    private long[] parseRange(String range, long fileLength) {
        String value = range.substring("bytes=".length());
        long start;
        long end;
        int dash = value.indexOf('-');
        if (dash == 0) {
            // 后缀：bytes=-N 取最后 N 字节
            long suffix = Long.parseLong(value.substring(1));
            start = Math.max(0, fileLength - suffix);
            end = fileLength - 1;
        } else if (dash == value.length() - 1) {
            // bytes=start-
            start = Long.parseLong(value.substring(0, dash));
            end = fileLength - 1;
        } else {
            // bytes=start-end
            start = Long.parseLong(value.substring(0, dash));
            end = Long.parseLong(value.substring(dash + 1));
        }
        if (start < 0) start = 0;
        if (end >= fileLength) end = fileLength - 1;
        return new long[]{start, end};
    }

    /**
     * 按扩展名返回 MIME 类型
     */
    private String contentType(String filename) {
        String name = filename.toLowerCase();
        if (name.endsWith(".mp4")) return "video/mp4";
        if (name.endsWith(".webm")) return "video/webm";
        if (name.endsWith(".mov")) return "video/quicktime";
        if (name.endsWith(".m3u8")) return "application/vnd.apple.mpegurl";
        return "application/octet-stream";
    }
}
