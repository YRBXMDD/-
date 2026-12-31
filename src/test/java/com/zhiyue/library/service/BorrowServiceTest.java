package com.zhiyue.library.service;

import com.zhiyue.library.common.BusinessException;
import com.zhiyue.library.entity.Book;
import com.zhiyue.library.entity.BookReserve;
import com.zhiyue.library.entity.BorrowRecord;
import com.zhiyue.library.entity.User;
import com.zhiyue.library.mapper.BookMapper;
import com.zhiyue.library.mapper.BookReserveMapper;
import com.zhiyue.library.mapper.BorrowMapper;
import com.zhiyue.library.mapper.UserMapper;
import com.zhiyue.library.util.UserContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class BorrowServiceTest {

    @Mock private BorrowMapper borrowMapper;
    @Mock private BookMapper bookMapper;
    @Mock private UserMapper userMapper;
    @Mock private CacheService cacheService;
    @Mock private BookReserveMapper reserveMapper;
    @Mock private NotifyService notifyService;

    private BorrowService service;

    @BeforeEach
    void setUp() {
        service = new BorrowService(borrowMapper, bookMapper, userMapper, cacheService,
                reserveMapper, notifyService);
        ReflectionTestUtils.setField(service, "maxCount", 5);
        ReflectionTestUtils.setField(service, "borrowDays", 30);
        ReflectionTestUtils.setField(service, "renewDays", 15);
        ReflectionTestUtils.setField(service, "maxRenew", 1);
        ReflectionTestUtils.setField(service, "finePerDay", new BigDecimal("0.50"));
        User user = new User();
        user.setId(2L);
        user.setRole("READER");
        UserContext.set(user);
    }

    @AfterEach
    void tearDown() {
        UserContext.clear();
    }

    private User activeUser() {
        User user = new User();
        user.setId(2L);
        user.setStatus(1);
        return user;
    }

    private Book onShelfBook() {
        Book book = new Book();
        book.setId(1L);
        book.setTitle("活着");
        book.setStatus("ON_SHELF");
        book.setTotalStock(5);
        book.setAvailableStock(3);
        return book;
    }

    @Test
    void borrowRejectsOffShelfBook() {
        Book book = onShelfBook();
        book.setStatus("OFF_SHELF");
        when(userMapper.findByIdForUpdate(2L)).thenReturn(activeUser());
        when(bookMapper.findByIdForUpdate(1L)).thenReturn(book);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.borrow(1L));
        assertTrue(ex.getMessage().contains("已下架"));
        verify(borrowMapper, never()).insert(any());
    }

    @Test
    void borrowRejectsWhenMaxCountReached() {
        when(userMapper.findByIdForUpdate(2L)).thenReturn(activeUser());
        when(bookMapper.findByIdForUpdate(1L)).thenReturn(onShelfBook());
        when(borrowMapper.countActiveByUser(2L)).thenReturn(5L);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.borrow(1L));
        assertTrue(ex.getMessage().contains("最多同时借阅"));
        verify(bookMapper, never()).decreaseAvailable(anyLong());
    }

    @Test
    void borrowSuccessDecreasesStockAndSetsDueDate() {
        when(userMapper.findByIdForUpdate(2L)).thenReturn(activeUser());
        when(bookMapper.findByIdForUpdate(1L)).thenReturn(onShelfBook());
        when(borrowMapper.countActiveByUser(2L)).thenReturn(1L);
        when(borrowMapper.countActiveByUserAndBook(2L, 1L)).thenReturn(0L);
        when(bookMapper.decreaseAvailable(1L)).thenReturn(1);
        BorrowRecord saved = new BorrowRecord();
        saved.setId(99L);
        when(borrowMapper.findById(99L)).thenReturn(saved);
        final BorrowRecord[] captured = new BorrowRecord[1];
        doAnswer(inv -> {
            BorrowRecord rec = inv.getArgument(0);
            rec.setId(99L);
            captured[0] = rec;
            return 1;
        }).when(borrowMapper).insert(any(BorrowRecord.class));

        BorrowRecord result = service.borrow(1L);
        assertEquals(99L, result.getId());
        assertEquals(LocalDate.now().plusDays(30), captured[0].getDueDate());
        assertEquals(new BigDecimal("0.00"), captured[0].getFine());
        verify(bookMapper).findByIdForUpdate(1L);
        verify(bookMapper).decreaseAvailable(1L);
    }

    @Test
    void returnCalculatesOverdueFineAndRestoresStock() {
        BorrowRecord rec = new BorrowRecord();
        rec.setId(10L);
        rec.setUserId(2L);
        rec.setBookId(1L);
        rec.setStatus("OVERDUE");
        rec.setDueDate(LocalDate.now().minusDays(4));
        when(borrowMapper.findById(10L)).thenReturn(rec);
        when(borrowMapper.markReturned(eq(10L), any(), any(), any())).thenReturn(1);
        when(bookMapper.findByIdForUpdate(1L)).thenReturn(onShelfBook());
        when(bookMapper.increaseAvailable(1L)).thenReturn(1);
        when(borrowMapper.findById(10L)).thenReturn(rec);

        service.returnBook(10L);
        verify(borrowMapper).markReturned(eq(10L), eq(LocalDate.now()),
                eq(new BigDecimal("2.00")), contains("逾期 4 天"));
        verify(bookMapper).increaseAvailable(1L);
    }

    @Test
    void returnRollsBackWhenStockRestoreFails() {
        BorrowRecord rec = new BorrowRecord();
        rec.setId(10L);
        rec.setUserId(2L);
        rec.setBookId(1L);
        rec.setStatus("BORROWED");
        rec.setDueDate(LocalDate.now().plusDays(10));
        when(borrowMapper.findById(10L)).thenReturn(rec);
        when(borrowMapper.markReturned(eq(10L), any(), any(), any())).thenReturn(1);
        when(bookMapper.findByIdForUpdate(1L)).thenReturn(onShelfBook());
        when(bookMapper.increaseAvailable(1L)).thenReturn(0);

        assertThrows(BusinessException.class, () -> service.returnBook(10L));
    }

    @Test
    void borrowRejectsWhenHeadReserveBelongsToAnotherUser() {
        when(userMapper.findByIdForUpdate(2L)).thenReturn(activeUser());
        when(bookMapper.findByIdForUpdate(1L)).thenReturn(onShelfBook());
        BookReserve head = new BookReserve();
        head.setId(77L);
        head.setUserId(3L);
        when(reserveMapper.findFirstActiveByBook(1L)).thenReturn(head);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.borrow(1L));

        assertTrue(ex.getMessage().contains("已有读者预约"));
        verify(bookMapper, never()).decreaseAvailable(anyLong());
        verify(borrowMapper, never()).insert(any());
    }

    @Test
    void borrowByHeadReserveMarksReserveFulfilled() {
        when(userMapper.findByIdForUpdate(2L)).thenReturn(activeUser());
        when(bookMapper.findByIdForUpdate(1L)).thenReturn(onShelfBook());
        BookReserve head = new BookReserve();
        head.setId(77L);
        head.setUserId(2L);
        when(reserveMapper.findFirstActiveByBook(1L)).thenReturn(head);
        when(borrowMapper.countActiveByUser(2L)).thenReturn(0L);
        when(borrowMapper.countActiveByUserAndBook(2L, 1L)).thenReturn(0L);
        when(bookMapper.decreaseAvailable(1L)).thenReturn(1);
        when(borrowMapper.findById(99L)).thenReturn(new BorrowRecord());
        doAnswer(inv -> {
            BorrowRecord rec = inv.getArgument(0);
            rec.setId(99L);
            return 1;
        }).when(borrowMapper).insert(any(BorrowRecord.class));

        service.borrow(1L);

        verify(reserveMapper).updateStatus(77L, "FULFILLED");
        verify(bookMapper).decreaseAvailable(1L);
    }

    @Test
    void renewRejectsOverdueRecord() {
        BorrowRecord rec = new BorrowRecord();
        rec.setId(10L);
        rec.setUserId(2L);
        rec.setStatus("OVERDUE");
        rec.setDueDate(LocalDate.now().minusDays(1));
        when(borrowMapper.findById(10L)).thenReturn(rec);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.renew(10L));
        assertTrue(ex.getMessage().contains("逾期"));
    }
}
