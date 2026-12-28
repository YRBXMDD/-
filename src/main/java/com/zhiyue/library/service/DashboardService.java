package com.zhiyue.library.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.zhiyue.library.entity.BorrowRecord;
import com.zhiyue.library.mapper.BookMapper;
import com.zhiyue.library.mapper.BorrowMapper;
import com.zhiyue.library.mapper.UserMapper;
import com.zhiyue.library.util.UserContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 数据可视化服务：为首页仪表盘提供统计指标、分类分布、近 6 个月借还趋势、热门图书等数据。
 * 全局统计结果缓存到 Redis，读者个人统计实时查询。
 */
@Service
public class DashboardService {

    private final BookMapper bookMapper;
    private final BorrowMapper borrowMapper;
    private final UserMapper userMapper;
    private final BookService bookService;
    private final CacheService cacheService;

    @Value("${redis.dashboard-ttl.seconds:60}")
    private long dashboardTtlSeconds;

    public DashboardService(BookMapper bookMapper, BorrowMapper borrowMapper, UserMapper userMapper,
                            BookService bookService, CacheService cacheService) {
        this.bookMapper = bookMapper;
        this.borrowMapper = borrowMapper;
        this.userMapper = userMapper;
        this.bookService = bookService;
        this.cacheService = cacheService;
    }

    @SuppressWarnings("unchecked")
    public Map<String, Object> stats() {
        Map<String, Object> base = cacheService.get("dashboard:stats", new TypeReference<Map<String, Object>>() {
        });
        if (base == null) {
            base = buildBaseStats();
            cacheService.set("dashboard:stats", base, dashboardTtlSeconds);
        }
        Map<String, Object> result = new LinkedHashMap<>(base);
        result.put("my", buildMyStats());
        // 读者只能看到自己的最近借阅记录，避免暴露其他读者的借阅隐私
        if (!"ADMIN".equals(UserContext.get().getRole())) {
            result.put("recentBorrows", borrowMapper.findPage(null, null, UserContext.userId(), 0, 6));
        }
        return result;
    }

    private Map<String, Object> buildBaseStats() {
        Map<String, Object> data = new LinkedHashMap<>();

        Map<String, Object> overview = new LinkedHashMap<>();
        overview.put("bookTitles", bookMapper.countAll());
        overview.put("totalStock", bookMapper.sumTotalStock());
        overview.put("availableStock", bookMapper.sumAvailableStock());
        overview.put("userCount", userMapper.countAll());
        overview.put("borrowedCount", borrowMapper.countByStatus("BORROWED"));
        overview.put("overdueCount", borrowMapper.countByStatus("OVERDUE"));
        overview.put("activeBorrows", borrowMapper.countByStatus("BORROWED") + borrowMapper.countByStatus("OVERDUE"));
        overview.put("todayBorrows", borrowMapper.countTodayBorrows(LocalDate.now()));
        overview.put("totalBorrows", borrowMapper.countAll());
        data.put("overview", overview);

        List<Map<String, Object>> categoryStats = new ArrayList<>();
        for (Map<String, Object> row : bookMapper.countByCategory()) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("name", row.get("name"));
            item.put("value", ((Number) row.get("value")).longValue());
            categoryStats.add(item);
        }
        data.put("categoryStats", categoryStats);

        // 近 6 个月（含本月）借阅 / 归还趋势
        YearMonth current = YearMonth.now();
        YearMonth startMonth = current.minusMonths(5);
        LocalDate start = startMonth.atDay(1);
        Map<String, Long> borrowMap = toMonthCount(borrowMapper.monthlyBorrowStats(start));
        Map<String, Long> returnMap = toMonthCount(borrowMapper.monthlyReturnStats(start));

        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM");
        List<Map<String, Object>> monthlyTrend = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            String month = startMonth.plusMonths(i).format(fmt);
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("month", month);
            item.put("borrows", borrowMap.getOrDefault(month, 0L));
            item.put("returns", returnMap.getOrDefault(month, 0L));
            monthlyTrend.add(item);
        }
        data.put("monthlyTrend", monthlyTrend);

        data.put("hotBooks", bookService.hot(5));

        List<BorrowRecord> recent = borrowMapper.findPage(null, null, null, 0, 6);
        data.put("recentBorrows", recent);
        return data;
    }

    private Map<String, Object> buildMyStats() {
        Long userId = UserContext.userId();
        Map<String, Object> my = new LinkedHashMap<>();
        my.put("active", borrowMapper.countActiveByUser(userId));
        my.put("overdue", borrowMapper.countByUserAndStatus(userId, "OVERDUE"));
        my.put("returned", borrowMapper.countByUserAndStatus(userId, "RETURNED"));
        my.put("total", borrowMapper.countByUser(userId));
        return my;
    }

    private Map<String, Long> toMonthCount(List<Map<String, Object>> rows) {
        Map<String, Long> map = new LinkedHashMap<>();
        for (Map<String, Object> row : rows) {
            Object month = row.get("month");
            Object cnt = row.get("cnt");
            if (month != null && cnt instanceof Number number) {
                map.put(month.toString(), number.longValue());
            }
        }
        return map;
    }
}
