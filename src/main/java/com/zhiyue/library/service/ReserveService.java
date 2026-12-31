package com.zhiyue.library.service;

import com.zhiyue.library.common.BusinessException;
import com.zhiyue.library.entity.Book;
import com.zhiyue.library.entity.BookReserve;
import com.zhiyue.library.entity.User;
import com.zhiyue.library.mapper.BookMapper;
import com.zhiyue.library.mapper.BookReserveMapper;
import com.zhiyue.library.mapper.BorrowMapper;
import com.zhiyue.library.util.UserContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/** 图书预约服务：无库存时预约，到书提醒，7 天有效，过期自动释放 */
@Service
public class ReserveService {

    private static final Logger log = LoggerFactory.getLogger(ReserveService.class);
    private static final int RESERVE_DAYS = 7;

    private final BookReserveMapper reserveMapper;
    private final BookMapper bookMapper;
    private final BorrowMapper borrowMapper;

    @Value("${app.borrow.max-count:5}")
    private int maxCount;

    public ReserveService(BookReserveMapper reserveMapper, BookMapper bookMapper, BorrowMapper borrowMapper) {
        this.reserveMapper = reserveMapper;
        this.bookMapper = bookMapper;
        this.borrowMapper = borrowMapper;
    }

    @Transactional(rollbackFor = Exception.class)
    public BookReserve create(Long bookId) {
        User user = requireLogin();
        if (bookId == null) {
            throw new BusinessException("请选择要预约的图书");
        }
        // 与借书/还书统一按图书行加锁，避免并发下产生“有库存却被预约占用”的不一致状态
        Book book = bookMapper.findByIdForUpdate(bookId);
        if (book == null) {
            throw new BusinessException(404, "图书不存在");
        }
        if (!"ON_SHELF".equals(book.getStatus())) {
            throw new BusinessException("《" + book.getTitle() + "》已下架，暂不可预约");
        }
        if (book.getAvailableStock() != null && book.getAvailableStock() > 0) {
            throw new BusinessException("当前有可借库存，请直接借阅");
        }
        // 预约同样受在借上限约束，且已借阅该书时无需预约（避免“借着自己手里的书还占预约位”）
        if (borrowMapper.countActiveByUserAndBook(user.getId(), bookId) > 0) {
            throw new BusinessException("您当前已借阅《" + book.getTitle() + "》，归还前无需预约");
        }
        if (borrowMapper.countActiveByUser(user.getId()) >= maxCount) {
            throw new BusinessException("每位读者最多同时借阅 " + maxCount + " 册，请先归还部分图书后再预约");
        }
        LocalDateTime now = LocalDateTime.now();
        // 先释放尚未被定时任务清理的过期预约，避免唯一约束误判为重复预约
        reserveMapper.expireByUserAndBook(user.getId(), bookId, now);
        if (reserveMapper.findActiveByUserAndBook(user.getId(), bookId) != null) {
            throw new BusinessException("您已预约该书，请等待到书通知");
        }
        BookReserve reserve = new BookReserve();
        reserve.setUserId(user.getId());
        reserve.setBookId(bookId);
        reserve.setExpiresAt(LocalDateTime.now().plusDays(RESERVE_DAYS));
        reserveMapper.insert(reserve);
        return reserveMapper.findById(reserve.getId());
    }

    @Transactional(rollbackFor = Exception.class)
    public void cancel(Long id) {
        User user = requireLogin();
        BookReserve reserve = reserveMapper.findById(id);
        if (reserve == null) {
            throw new BusinessException(404, "预约记录不存在");
        }
        if (!"ADMIN".equals(user.getRole()) && !reserve.getUserId().equals(user.getId())) {
            throw new BusinessException(403, "无权取消他人预约");
        }
        if (!"WAITING".equals(reserve.getStatus())) {
            throw new BusinessException("该预约已结束，无法取消");
        }
        reserveMapper.updateStatus(id, "CANCELLED");
    }

    public List<BookReserve> listMy() {
        return reserveMapper.findByUser(requireLogin().getId(), 50);
    }

    public List<BookReserve> listAll() {
        if (!"ADMIN".equals(requireLogin().getRole())) {
            throw new BusinessException(403, "无权查看全部预约");
        }
        return reserveMapper.findAllForAdmin(100);
    }

    /** 每 10 分钟释放过期预约 */
    @Scheduled(fixedDelay = 600_000)
    public void expireWaiting() {
        try {
            int count = reserveMapper.expireWaiting(LocalDateTime.now());
            if (count > 0) {
                log.info("预约过期清理：已释放 {} 条预约", count);
            }
        } catch (Exception e) {
            log.warn("预约过期清理失败：{}", e.getMessage());
        }
    }

    private User requireLogin() {
        User user = UserContext.get();
        if (user == null) {
            throw new BusinessException(401, "请先登录");
        }
        return user;
    }
}
