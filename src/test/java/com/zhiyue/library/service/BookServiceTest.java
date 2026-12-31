package com.zhiyue.library.service;

import com.zhiyue.library.common.BusinessException;
import com.zhiyue.library.dto.BookSaveRequest;
import com.zhiyue.library.entity.Book;
import com.zhiyue.library.entity.Category;
import com.zhiyue.library.mapper.BookMapper;
import com.zhiyue.library.mapper.BorrowMapper;
import com.zhiyue.library.mapper.CategoryMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BookServiceTest {

    @Mock private BookMapper bookMapper;
    @Mock private CategoryMapper categoryMapper;
    @Mock private BorrowMapper borrowMapper;
    @Mock private CacheService cacheService;
    @Mock private UploadService uploadService;

    private BookService service;

    @BeforeEach
    void setUp() {
        service = new BookService(bookMapper, categoryMapper, borrowMapper, cacheService, uploadService);
        lenient().when(categoryMapper.findById(1L)).thenReturn(new Category());
    }

    private BookSaveRequest validRequest() {
        BookSaveRequest req = new BookSaveRequest();
        req.setIsbn("9787506365437");
        req.setTitle("活着");
        req.setAuthor("余华");
        req.setCategoryId(1L);
        req.setPrice(new BigDecimal("39.50"));
        req.setTotalStock(5);
        return req;
    }

    @Test
    void createRejectsInvalidIsbn() {
        BookSaveRequest req = validRequest();
        req.setIsbn("abc123");
        assertThrows(BusinessException.class, () -> service.create(req));
        verify(bookMapper, never()).insert(any());
    }

    @Test
    void createRejectsExternalCoverUrl() {
        BookSaveRequest req = validRequest();
        req.setCoverUrl("https://evil.example.com/cover.png");
        BusinessException ex = assertThrows(BusinessException.class, () -> service.create(req));
        assertTrue(ex.getMessage().contains("封面地址"));
        verify(bookMapper, never()).insert(any());
    }

    @Test
    void createRejectsCoverUrlPathTraversal() {
        BookSaveRequest req = validRequest();
        req.setCoverUrl("/uploads/202612/../../WEB-INF/web.xml");
        BusinessException ex = assertThrows(BusinessException.class, () -> service.create(req));
        assertTrue(ex.getMessage().contains("封面地址"));
        verify(bookMapper, never()).insert(any());
    }

    @Test
    void createRejectsNegativePrice() {
        BookSaveRequest req = validRequest();
        req.setPrice(new BigDecimal("-1"));
        BusinessException ex = assertThrows(BusinessException.class, () -> service.create(req));
        assertTrue(ex.getMessage().contains("价格"));
    }

    @Test
    void updateRejectsTotalStockLessThanBorrowed() {
        Book existing = new Book();
        existing.setId(1L);
        existing.setTotalStock(5);
        existing.setAvailableStock(3);
        when(bookMapper.findByIdForUpdate(1L)).thenReturn(existing);

        BookSaveRequest req = validRequest();
        req.setTotalStock(1);
        BusinessException ex = assertThrows(BusinessException.class, () -> service.update(1L, req));
        assertTrue(ex.getMessage().contains("总库存不能小于当前借出数量"));
    }
}
