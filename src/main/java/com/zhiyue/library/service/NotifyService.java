package com.zhiyue.library.service;

import com.zhiyue.library.common.BusinessException;
import com.zhiyue.library.entity.BookReserve;
import com.zhiyue.library.entity.BorrowRecord;
import com.zhiyue.library.entity.SysNotify;
import com.zhiyue.library.mapper.BorrowMapper;
import com.zhiyue.library.mapper.SysNotifyMapper;
import com.zhiyue.library.util.UserContext;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;

/** 读者消息中心：到期/逾期提醒、预约到书提醒与定时生成 */
@Service
public class NotifyService {

    private static final Logger log = LoggerFactory.getLogger(NotifyService.class);

    private final SysNotifyMapper notifyMapper;
    private final BorrowMapper borrowMapper;

    @Value("${app.borrow.fine-per-day:0.50}")
    private String finePerDay;
    @Value("${app.borrow.max-renew:1}")
    private int maxRenew;
    @Value("${app.borrow.renew-days:15}")
    private int renewDays;

    public NotifyService(SysNotifyMapper notifyMapper, BorrowMapper borrowMapper) {
        this.notifyMapper = notifyMapper;
        this.borrowMapper = borrowMapper;
    }

    public List<SysNotify> listMy() {
        return notifyMapper.findByUser(requireLogin(), 50);
    }

    public long unreadCount() {
        return notifyMapper.countUnread(requireLogin());
    }

    public void markRead(Long id) {
        if (notifyMapper.markRead(id, requireLogin()) == 0) {
            throw new BusinessException(404, "消息不存在");
        }
    }

    public void markAllRead() {
        notifyMapper.markAllRead(requireLogin());
    }

    /** 写入消息并按业务记录 + 类型去重 */
    public void notify(Long userId, Long borrowRecordId, Long reserveId, String type, String title, String content) {
        if (notifyMapper.countDuplicate(borrowRecordId, reserveId, type) > 0) {
            return;
        }
        SysNotify message = new SysNotify();
        message.setUserId(userId);
        message.setBorrowRecordId(borrowRecordId);
        message.setReserveId(reserveId);
        message.setType(type);
        message.setTitle(title);
        message.setContent(content);
        notifyMapper.insert(message);
    }

    public void notifyReserveReady(BookReserve reserve) {
        notify(reserve.getUserId(), null, reserve.getId(), "RESERVE_READY",
                "预约图书已可借：《" + reserve.getBookTitle() + "》",
                "您预约的《" + reserve.getBookTitle() + "》已归还入馆，请尽快在“我的借阅”中办理借阅，预约 7 天内有效。");
    }

    /** 应用启动后补跑并每小时巡检一次：避免服务在 09:00 之后启动导致当天提醒缺失（按记录+类型去重，不会重复发送） */
    @Scheduled(initialDelay = 20_000, fixedDelay = 3_600_000)
    public void warmUpReminders() {
        generateReminders();
    }

    /** 每天 09:00 生成 3 天内到期与已逾期提醒 */
    @Scheduled(cron = "0 0 9 * * ?")
    public void generateReminders() {
        try {
            LocalDate today = LocalDate.now();
            for (BorrowRecord r : borrowMapper.findDueSoon(today, today.plusDays(3))) {
                notify(r.getUserId(), r.getId(), null, "DUE_SOON",
                        "借阅即将到期：《" + r.getBookTitle() + "》",
                        "应还日期为 " + r.getDueDate() + "，请按时归还或办理续借（每本可续借 "
                                + maxRenew + " 次，每次 +" + renewDays + " 天）。");
            }
            // 逾期记录分批扫描（每批 200 条，最多 5000 条），避免只提醒前 100 条导致部分读者收不到
            int batchSize = 200;
            for (int offset = 0; offset < 5000; offset += batchSize) {
                List<BorrowRecord> overdue = borrowMapper.findPage(null, "OVERDUE", null, offset, batchSize);
                if (overdue.isEmpty()) {
                    break;
                }
                for (BorrowRecord r : overdue) {
                    notify(r.getUserId(), r.getId(), null, "OVERDUE",
                            "借阅已逾期：《" + r.getBookTitle() + "》",
                            "应还日期为 " + r.getDueDate() + "，逾期罚金按 ¥" + finePerDay + "/天计收，请尽快归还。");
                }
                if (overdue.size() < batchSize) {
                    break;
                }
            }
        } catch (Exception e) {
            log.warn("生成借阅提醒失败：{}", e.getMessage());
        }
    }

    private Long requireLogin() {
        Long userId = UserContext.userId();
        if (userId == null) {
            throw new BusinessException(401, "请先登录");
        }
        return userId;
    }
}
