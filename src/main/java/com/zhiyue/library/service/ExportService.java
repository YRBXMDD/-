package com.zhiyue.library.service;

import com.zhiyue.library.entity.Book;
import com.zhiyue.library.entity.BorrowRecord;
import com.zhiyue.library.entity.FinePayment;
import com.zhiyue.library.mapper.BookMapper;
import com.zhiyue.library.mapper.BorrowMapper;
import com.zhiyue.library.mapper.FinePaymentMapper;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 报表导出数据读取：把导出所需的查询封装在 Service 层，
 * 避免 ExportController 直接依赖 Mapper 而绕过业务分层。
 */
@Service
public class ExportService {

    private final BookMapper bookMapper;
    private final BorrowMapper borrowMapper;
    private final FinePaymentMapper finePaymentMapper;

    public ExportService(BookMapper bookMapper, BorrowMapper borrowMapper, FinePaymentMapper finePaymentMapper) {
        this.bookMapper = bookMapper;
        this.borrowMapper = borrowMapper;
        this.finePaymentMapper = finePaymentMapper;
    }

    public List<Book> books() {
        return bookMapper.findAllForExport();
    }

    public List<BorrowRecord> borrows() {
        return borrowMapper.findAllForExport();
    }

    public List<FinePayment> fines() {
        return finePaymentMapper.findAllForExport();
    }
}
