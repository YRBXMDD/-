package com.zhiyue.library.service;

import com.zhiyue.library.common.BusinessException;
import com.zhiyue.library.common.PageResult;
import com.zhiyue.library.common.PageUtils;
import com.zhiyue.library.entity.Book;
import com.zhiyue.library.entity.BookReserve;
import com.zhiyue.library.entity.BorrowRecord;
import com.zhiyue.library.entity.User;
import com.zhiyue.library.mapper.BookMapper;
import com.zhiyue.library.mapper.BookReserveMapper;
import com.zhiyue.library.mapper.BorrowMapper;
import com.zhiyue.library.mapper.UserMapper;
import com.zhiyue.library.util.UserContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Set;

/**
 * 借阅服务：借书、还书、续借（核心业务流程）
 * 借出 / 归还会同时修改图书库存与借阅记录，使用 Spring 声明式事务保证数据一致性。
 */
@Service
public class BorrowService {

    private static final Logger log = LoggerFactory.getLogger(BorrowService.class);
    private static final Set<String> STATUSES = Set.of("BORROWED", "RETURNED", "OVERDUE");

    private final BorrowMapper borrowMapper;
    private final BookMapper bookMapper;
    private final UserMapper userMapper;
    private final CacheService cacheService;
    private final BookReserveMapper reserveMapper;
    private final NotifyService notifyService;

    @Value("${app.borrow.max-count:5}")
    private int maxCount;
    @Value("${app.borrow.days:30}")
    private int borrowDays;
    @Value("${app.borrow.renew-days:15}")
    private int renewDays;
    @Value("${app.borrow.max-renew:1}")
    private int maxRenew;
    @Value("${app.borrow.fine-per-day:0.50}")
    private BigDecimal finePerDay;

    public BorrowService(BorrowMapper borrowMapper, BookMapper bookMapper, UserMapper userMapper,
                         CacheService cacheService, BookReserveMapper reserveMapper, NotifyService notifyService) {
        this.borrowMapper = borrowMapper;
        this.bookMapper = bookMapper;
        this.userMapper = userMapper;
        this.cacheService = cacheService;
        this.reserveMapper = reserveMapper;
        this.notifyService = notifyService;
    }

    /**
     * 借书：校验图书状态/库存/借阅上限/重复借阅 → 原子扣减库存 → 新增借阅记录
     */
    @Transactional(rollbackFor = Exception.class)
    public BorrowRecord borrow(Long bookId) {
        User user = requireLogin();
        // 锁定当前用户行：同一用户的并发借阅请求将串行执行，避免并发下突破上限或重复借阅
        User locked = userMapper.findByIdForUpdate(user.getId());
        if (locked == null || locked.getStatus() == null || locked.getStatus() != 1) {
            throw new BusinessException(401, "账号不存在或已被禁用，请重新登录");
        }
        if (bookId == null) {
            throw new BusinessException("请选择要借阅的图书");
        }
        // 统一锁顺序：先锁用户行，再锁图书行；与 BookService.update 的库存快照重算串行化
        Book book = bookMapper.findByIdForUpdate(bookId);
        if (book == null) {
            throw new BusinessException(404, "图书不存在");
        }
        if (!"ON_SHELF".equals(book.getStatus())) {
            throw new BusinessException("《" + book.getTitle() + "》已下架，暂不可借阅");
        }
        if (book.getAvailableStock() == null || book.getAvailableStock() <= 0) {
            throw new BusinessException("《" + book.getTitle() + "》已全部借出，暂时无法借阅");
        }
        // 预约队列：存在有效预约时仅队首（最早预约且未过期）可借，防止非预约人抢借与后预约者插队
        BookReserve headReserve = reserveMapper.findFirstActiveByBook(bookId);
        if (headReserve != null && !headReserve.getUserId().equals(user.getId())) {
            throw new BusinessException("《" + book.getTitle() + "》已有读者预约，请等待预约或选择其他图书");
        }
        long activeCount = borrowMapper.countActiveByUser(user.getId());
        if (activeCount >= maxCount) {
            throw new BusinessException("每位读者最多同时借阅 " + maxCount + " 册，请先归还部分图书");
        }
        if (borrowMapper.countActiveByUserAndBook(user.getId(), bookId) > 0) {
            throw new BusinessException("您已借阅《" + book.getTitle() + "》且尚未归还，请勿重复借阅");
        }
        int updated = bookMapper.decreaseAvailable(bookId);
        if (updated == 0) {
            throw new BusinessException("图书库存不足，借阅失败，请稍后重试");
        }

        LocalDate today = LocalDate.now();
        BorrowRecord record = new BorrowRecord();
        record.setUserId(user.getId());
        record.setBookId(bookId);
        record.setBorrowDate(today);
        record.setDueDate(today.plusDays(borrowDays));
        record.setStatus("BORROWED");
        record.setRenewCount(0);
        record.setFine(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        borrowMapper.insert(record);
        if (headReserve != null) {
            reserveMapper.updateStatus(headReserve.getId(), "FULFILLED");
        }
        evictCaches();
        return borrowMapper.findById(record.getId());
    }

    /**
     * 还书：校验归属 → 计算逾期天数与罚金 → 更新记录 → 恢复库存
     */
    @Transactional(rollbackFor = Exception.class)
    public BorrowRecord returnBook(Long id) {
        User user = requireLogin();
        BorrowRecord record = borrowMapper.findById(id);
        if (record == null) {
            throw new BusinessException(404, "借阅记录不存在");
        }
        boolean admin = "ADMIN".equals(user.getRole());
        if (!admin && !record.getUserId().equals(user.getId())) {
            throw new BusinessException(403, "无权归还他人借阅的图书");
        }
        if ("RETURNED".equals(record.getStatus())) {
            throw new BusinessException("该借阅记录已归还，请勿重复操作");
        }

        LocalDate today = LocalDate.now();
        long overdueDays = Math.max(0, ChronoUnit.DAYS.between(record.getDueDate(), today));
        BigDecimal fine = finePerDay.multiply(BigDecimal.valueOf(overdueDays))
                .setScale(2, RoundingMode.HALF_UP);
        String remark = overdueDays > 0
                ? "逾期 " + overdueDays + " 天，罚金 " + fine + " 元"
                : record.getRemark();

        int updated = borrowMapper.markReturned(id, today, fine, remark);
        if (updated == 0) {
            throw new BusinessException("归还失败，借阅状态已变更，请刷新后重试");
        }
        // 锁定图书行后恢复库存，并校验影响行数，避免并发编辑库存导致库存静默丢失
        Book book = bookMapper.findByIdForUpdate(record.getBookId());
        if (book == null) {
            throw new BusinessException(404, "关联图书不存在，无法恢复库存");
        }
        int restored = bookMapper.increaseAvailable(record.getBookId());
        if (restored == 0) {
            throw new BusinessException("库存恢复失败，请刷新后重试或联系管理员");
        }
        BookReserve nextReserve = reserveMapper.findFirstActiveByBook(record.getBookId());
        if (nextReserve != null) {
            notifyService.notifyReserveReady(nextReserve);
        }
        evictCaches();
        return borrowMapper.findById(id);
    }

    /**
     * 续借：仅本人、未逾期、未归还且未超过续借次数时可续借
     */
    @Transactional(rollbackFor = Exception.class)
    public BorrowRecord renew(Long id) {
        User user = requireLogin();
        BorrowRecord record = borrowMapper.findById(id);
        if (record == null) {
            throw new BusinessException(404, "借阅记录不存在");
        }
        if (!record.getUserId().equals(user.getId())) {
            throw new BusinessException(403, "只能续借自己的借阅记录");
        }
        if ("RETURNED".equals(record.getStatus())) {
            throw new BusinessException("已归还的图书无需续借");
        }
        if (record.getRenewCount() != null && record.getRenewCount() >= maxRenew) {
            throw new BusinessException("每本图书最多续借 " + maxRenew + " 次");
        }
        if (LocalDate.now().isAfter(record.getDueDate())) {
            throw new BusinessException("图书已逾期，无法续借，请先归还");
        }
        int updated = borrowMapper.renew(id, record.getDueDate().plusDays(renewDays), maxRenew);
        if (updated == 0) {
            throw new BusinessException("续借失败，记录状态已变更，请刷新后重试");
        }
        evictCaches();
        return borrowMapper.findById(id);
    }

    public PageResult<BorrowRecord> pageMy(String keyword, String status, Integer page, Integer size) {
        Long userId = requireLogin().getId();
        return pageInternal(keyword, status, userId, page, size);
    }

    public PageResult<BorrowRecord> pageAll(String keyword, String status, Integer page, Integer size) {
        return pageInternal(keyword, status, null, page, size);
    }

    /** 定时任务：把到期未归还的记录标记为 OVERDUE（启动 5 秒后执行一次，之后每 10 分钟执行） */
    @Scheduled(initialDelay = 5000, fixedDelay = 600_000)
    public void refreshOverdue() {
        int count = borrowMapper.markOverdue(LocalDate.now());
        if (count > 0) {
            log.info("逾期任务：已将 {} 条到期的借阅记录标记为逾期", count);
            evictCaches();
        }
    }

    private PageResult<BorrowRecord> pageInternal(String keyword, String status, Long userId,
                                                  Integer page, Integer size) {
        int p = PageUtils.page(page);
        int s = PageUtils.size(size);
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        String st = status == null || status.isBlank() ? null : status.trim().toUpperCase();
        if (st != null && !STATUSES.contains(st)) {
            throw new BusinessException("借阅状态参数不正确");
        }
        long total = borrowMapper.countPage(kw, st, userId);
        List<BorrowRecord> list = total == 0 ? List.of()
                : borrowMapper.findPage(kw, st, userId, PageUtils.offset(p, s), s);
        return PageResult.of(total, p, s, list);
    }

    private User requireLogin() {
        User user = UserContext.get();
        if (user == null) {
            throw new BusinessException(401, "请先登录");
        }
        return user;
    }

    private void evictCaches() {
        cacheService.evictAfterCommit(() -> {
            cacheService.evictByPrefix("books:");
            cacheService.evict("dashboard:stats");
        });
    }
}
