package com.zhiyue.library.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.zhiyue.library.common.BusinessException;
import com.zhiyue.library.common.PageResult;
import com.zhiyue.library.common.PageUtils;
import com.zhiyue.library.dto.BookSaveRequest;
import com.zhiyue.library.entity.Book;
import com.zhiyue.library.mapper.BookMapper;
import com.zhiyue.library.mapper.BorrowMapper;
import com.zhiyue.library.mapper.CategoryMapper;
import com.zhiyue.library.util.Valid;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 图书服务：多条件分页查询（Redis 缓存）、详情、新增、修改、删除
 */
@Service
public class BookService {

    private static final Set<String> STATUSES = Set.of("ON_SHELF", "OFF_SHELF");
    private static final Set<String> SORTS = Set.of("newest", "hot", "title", "stock");
    private static final Pattern ISBN_PATTERN = Pattern.compile("^[0-9Xx-]{10,20}$");
    /** 封面地址白名单：仅接受上传接口生成的 /uploads/yyyyMM/32位十六进制.ext，避免任意路径写入与误删他人封面 */
    private static final Pattern COVER_URL_PATTERN =
            Pattern.compile("^/uploads/\\d{6}/[0-9a-f]{32}\\.(jpg|jpeg|png|gif|webp)$");

    private final BookMapper bookMapper;
    private final CategoryMapper categoryMapper;
    private final BorrowMapper borrowMapper;
    private final CacheService cacheService;
    private final UploadService uploadService;

    public BookService(BookMapper bookMapper, CategoryMapper categoryMapper,
                       BorrowMapper borrowMapper, CacheService cacheService, UploadService uploadService) {
        this.bookMapper = bookMapper;
        this.categoryMapper = categoryMapper;
        this.borrowMapper = borrowMapper;
        this.cacheService = cacheService;
        this.uploadService = uploadService;
    }

    public PageResult<Book> page(String keyword, Long categoryId, String status, Boolean availableOnly,
                                 String sort, Integer page, Integer size) {
        int p = PageUtils.page(page);
        int s = PageUtils.size(size);
        String kw = keyword == null || keyword.isBlank() ? null : keyword.trim();
        if (kw != null && kw.length() > 50) {
            throw new BusinessException("搜索关键词不能超过 50 个字符");
        }
        String st = status == null || status.isBlank() ? null : status.trim().toUpperCase();
        if (st != null && !STATUSES.contains(st)) {
            throw new BusinessException("图书状态参数不正确");
        }
        String sortBy = sort == null || !SORTS.contains(sort) ? "newest" : sort;

        String cacheKey = "books:page:" + (kw == null ? "-" : kw) + ":" + (categoryId == null ? "-" : categoryId)
                + ":" + (st == null ? "-" : st) + ":" + (availableOnly != null && availableOnly) + ":"
                + sortBy + ":" + p + ":" + s;
        PageResult<Book> cached = cacheService.get(cacheKey, new TypeReference<PageResult<Book>>() {
        });
        if (cached != null) {
            return cached;
        }

        long total = bookMapper.countPage(kw, categoryId, st, availableOnly);
        List<Book> list = total == 0 ? List.of()
                : bookMapper.findPage(kw, categoryId, st, availableOnly, sortBy, PageUtils.offset(p, s), s);
        PageResult<Book> result = PageResult.of(total, p, s, list);
        cacheService.set(cacheKey, result);
        return result;
    }

    public Book getById(Long id) {
        String cacheKey = "books:detail:" + id;
        Book cached = cacheService.get(cacheKey, new TypeReference<Book>() {
        });
        if (cached != null) {
            return cached;
        }
        Book book = bookMapper.findById(id);
        if (book == null) {
            throw new BusinessException(404, "图书不存在");
        }
        cacheService.set(cacheKey, book);
        return book;
    }

    public Book create(BookSaveRequest req) {
        Book book = new Book();
        applyRequest(book, req, true);
        book.setAvailableStock(book.getTotalStock());
        book.setBorrowCount(0);
        book.setStatus(req.getStatus() == null ? "ON_SHELF" : normalizeStatus(req.getStatus()));
        try {
            bookMapper.insert(book);
        } catch (DuplicateKeyException e) {
            throw new BusinessException("该 ISBN 已存在：" + book.getIsbn());
        }
        evictCaches();
        return bookMapper.findById(book.getId());
    }

    @Transactional(rollbackFor = Exception.class)
    public Book update(Long id, BookSaveRequest req) {
        // 锁定图书行后再计算在借数量与可借库存，避免并发借还导致快照过期
        Book existing = bookMapper.findByIdForUpdate(id);
        if (existing == null) {
            throw new BusinessException(404, "图书不存在");
        }
        Book book = new Book();
        book.setId(id);
        applyRequest(book, req, false);
        book.setStatus(req.getStatus() == null ? existing.getStatus() : normalizeStatus(req.getStatus()));

        int borrowed = existing.getTotalStock() - existing.getAvailableStock();
        if (book.getTotalStock() < borrowed) {
            throw new BusinessException("总库存不能小于当前借出数量（" + borrowed + " 册）");
        }
        book.setAvailableStock(book.getTotalStock() - borrowed);
        try {
            bookMapper.update(book);
        } catch (DuplicateKeyException e) {
            throw new BusinessException("该 ISBN 已存在：" + book.getIsbn());
        }
        if (existing.getCoverUrl() != null && !existing.getCoverUrl().equals(book.getCoverUrl())) {
            // 事务提交后再清理旧封面文件，避免回滚造成页面引用失效的图片
            uploadService.deleteByUrlAfterCommit(existing.getCoverUrl());
        }
        evictCaches();
        return bookMapper.findById(id);
    }

    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        Book existing = bookMapper.findByIdForUpdate(id);
        if (existing == null) {
            throw new BusinessException(404, "图书不存在");
        }
        if (borrowMapper.countByBook(id) > 0) {
            throw new BusinessException("该图书存在借阅记录，无法删除，可将其状态改为“已下架”");
        }
        bookMapper.deleteById(id);
        uploadService.deleteByUrlAfterCommit(existing.getCoverUrl());
        evictCaches();
    }

    public List<Book> hot(int limit) {
        int n = Math.max(1, Math.min(limit, 20));
        String cacheKey = "books:hot:" + n;
        List<Book> cached = cacheService.get(cacheKey, new TypeReference<List<Book>>() {
        });
        if (cached != null) {
            return cached;
        }
        List<Book> list = bookMapper.findHot(n);
        cacheService.set(cacheKey, list);
        return list;
    }

    public void evictCaches() {
        cacheService.evictAfterCommit(() -> {
            cacheService.evictByPrefix("books:");
            cacheService.evict("categories:all", "dashboard:stats");
        });
    }

    private void applyRequest(Book book, BookSaveRequest req, boolean creating) {
        if (req == null) {
            throw new BusinessException("请求内容不能为空");
        }
        String isbn = Valid.requireText(req.getIsbn(), "ISBN", 10, 20);
        if (!ISBN_PATTERN.matcher(isbn).matches()) {
            throw new BusinessException("ISBN 格式不正确，应为 10~20 位数字、X 或连字符");
        }
        Book sameIsbn = bookMapper.findByIsbn(isbn);
        if (sameIsbn != null && (creating || !sameIsbn.getId().equals(book.getId()))) {
            throw new BusinessException("该 ISBN 已存在：" + sameIsbn.getTitle());
        }
        if (req.getCategoryId() == null || categoryMapper.findById(req.getCategoryId()) == null) {
            throw new BusinessException("请选择有效的图书分类");
        }
        Valid.check(req.getTotalStock() != null && req.getTotalStock() >= 0 && req.getTotalStock() <= 9999,
                "总库存需为 0~9999 的整数");
        BigDecimal price = req.getPrice() == null ? BigDecimal.ZERO : req.getPrice();
        Valid.check(price.compareTo(BigDecimal.ZERO) >= 0 && price.compareTo(new BigDecimal("99999")) <= 0,
                "价格需在 0~99999 元之间");

        book.setIsbn(isbn);
        book.setTitle(Valid.requireText(req.getTitle(), "书名", 1, 150));
        book.setAuthor(Valid.requireText(req.getAuthor(), "作者", 1, 100));
        book.setPublisher(limit(req.getPublisher(), 100, "出版社"));
        book.setPublishDate(req.getPublishDate());
        book.setCategoryId(req.getCategoryId());
        book.setPrice(price.setScale(2, java.math.RoundingMode.HALF_UP));
        book.setTotalStock(req.getTotalStock());
        book.setCoverUrl(normalizeCoverUrl(req.getCoverUrl()));
        book.setDescription(limit(req.getDescription(), 2000, "图书简介"));
    }

    /** 封面地址只允许为空（无封面）或上传接口返回的系统路径，防止写入任意 URL / 路径 */
    private String normalizeCoverUrl(String coverUrl) {
        String url = limit(coverUrl, 255, "封面地址");
        if (url == null) {
            return null;
        }
        if (!COVER_URL_PATTERN.matcher(url).matches()) {
            throw new BusinessException("封面地址不合法，请通过封面上传接口重新上传");
        }
        return url;
    }

    private String normalizeStatus(String status) {
        String s = status.trim().toUpperCase();
        if (!STATUSES.contains(s)) {
            throw new BusinessException("图书状态只能为 ON_SHELF 或 OFF_SHELF");
        }
        return s;
    }

    private String limit(String text, int max, String label) {
        if (text == null) {
            return null;
        }
        String t = text.trim();
        if (t.length() > max) {
            throw new BusinessException(label + "不能超过 " + max + " 个字符");
        }
        return t.isEmpty() ? null : t;
    }
}
