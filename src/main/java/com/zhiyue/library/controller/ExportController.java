package com.zhiyue.library.controller;

import com.zhiyue.library.annotation.LogOperation;
import com.zhiyue.library.annotation.RequireRole;
import com.zhiyue.library.entity.Book;
import com.zhiyue.library.entity.BorrowRecord;
import com.zhiyue.library.entity.FinePayment;
import com.zhiyue.library.service.ExportService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** 管理员 CSV 报表导出：图书清单、借阅记录、罚金缴费单（UTF-8 BOM，防 CSV 公式注入） */
@RestController
@RequestMapping("/api/export")
@RequireRole("ADMIN")
public class ExportController {

    private final ExportService exportService;

    public ExportController(ExportService exportService) {
        this.exportService = exportService;
    }

    @GetMapping("/books")
    @LogOperation(module = "报表导出", action = "导出图书清单")
    public void books(HttpServletResponse response) throws IOException {
        List<Book> list = exportService.books();
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"ID", "ISBN", "书名", "作者", "分类", "出版社", "出版日期", "定价",
                "总库存", "可借库存", "累计借阅", "状态", "封面地址"});
        for (Book b : list) {
            rows.add(new String[]{str(b.getId()), str(b.getIsbn()), str(b.getTitle()), str(b.getAuthor()),
                    str(b.getCategoryName()), str(b.getPublisher()), str(b.getPublishDate()), str(b.getPrice()),
                    str(b.getTotalStock()), str(b.getAvailableStock()), str(b.getBorrowCount()),
                    str(b.getStatus()), str(b.getCoverUrl())});
        }
        writeCsv(response, "books-" + LocalDate.now() + ".csv", rows);
    }

    @GetMapping("/borrows")
    @LogOperation(module = "报表导出", action = "导出借阅记录")
    public void borrows(HttpServletResponse response) throws IOException {
        List<BorrowRecord> list = exportService.borrows();
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"ID", "借阅人账号", "姓名", "书名", "ISBN", "借出日期", "应还日期",
                "归还日期", "状态", "续借次数", "罚金(元)", "备注"});
        for (BorrowRecord r : list) {
            rows.add(new String[]{str(r.getId()), str(r.getUsername()), str(r.getRealName()),
                    str(r.getBookTitle()), str(r.getBookIsbn()), str(r.getBorrowDate()),
                    str(r.getDueDate()), str(r.getReturnDate()), str(r.getStatus()),
                    str(r.getRenewCount()), str(r.getFine()), str(r.getRemark())});
        }
        writeCsv(response, "borrows-" + LocalDate.now() + ".csv", rows);
    }

    @GetMapping("/fines")
    @LogOperation(module = "报表导出", action = "导出罚金缴费单")
    public void fines(HttpServletResponse response) throws IOException {
        List<FinePayment> list = exportService.fines();
        List<String[]> rows = new ArrayList<>();
        rows.add(new String[]{"ID", "商户订单号", "用户账号", "姓名", "书名", "金额(元)",
                "渠道", "状态", "交易号", "支付时间", "创建时间"});
        for (FinePayment p : list) {
            rows.add(new String[]{str(p.getId()), str(p.getOutTradeNo()), str(p.getUsername()),
                    str(p.getRealName()), str(p.getBookTitle()), str(p.getAmount()),
                    str(p.getChannel()), str(p.getStatus()), str(p.getTradeNo()),
                    str(p.getPaidAt()), str(p.getCreatedAt())});
        }
        writeCsv(response, "fines-" + LocalDate.now() + ".csv", rows);
    }

    private void writeCsv(HttpServletResponse response, String filename, List<String[]> rows) throws IOException {
        response.setContentType("text/csv;charset=UTF-8");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=\"" + filename + "\"");
        StringBuilder sb = new StringBuilder("\uFEFF");
        for (String[] row : rows) {
            for (int i = 0; i < row.length; i++) {
                if (i > 0) sb.append(',');
                sb.append(escape(row[i]));
            }
            sb.append("\r\n");
        }
        response.getOutputStream().write(sb.toString().getBytes(StandardCharsets.UTF_8));
    }

    /** CSV 转义 + 防公式注入（忽略前导空白/制表符/回车后，以 = + - @ 开头即加单引号） */
    private String escape(String value) {
        String v = value == null ? "" : value;
        String trimmed = v.stripLeading();
        if (!trimmed.isEmpty() && (trimmed.charAt(0) == '=' || trimmed.charAt(0) == '+'
                || trimmed.charAt(0) == '-' || trimmed.charAt(0) == '@'
                || trimmed.charAt(0) == '\t' || trimmed.charAt(0) == '\r')) {
            v = "'" + v;
        }
        if (v.contains(",") || v.contains("\"") || v.contains("\n") || v.contains("\r") || v.contains("\t")) {
            return "\"" + v.replace("\"", "\"\"") + "\"";
        }
        return v;
    }

    private String str(Object value) {
        if (value == null) return "";
        if (value instanceof LocalDateTime dt) return dt.format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss"));
        return String.valueOf(value);
    }
}
