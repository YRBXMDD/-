package com.zhiyue.library.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.zhiyue.library.common.BusinessException;
import com.zhiyue.library.entity.Category;
import com.zhiyue.library.mapper.BookMapper;
import com.zhiyue.library.mapper.CategoryMapper;
import com.zhiyue.library.util.Valid;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.regex.Pattern;

/**
 * 图书分类服务
 */
@Service
public class CategoryService {

    private static final String CACHE_KEY = "categories:all";
    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Z0-9_]{2,20}$");

    private final CategoryMapper categoryMapper;
    private final BookMapper bookMapper;
    private final CacheService cacheService;

    public CategoryService(CategoryMapper categoryMapper, BookMapper bookMapper, CacheService cacheService) {
        this.categoryMapper = categoryMapper;
        this.bookMapper = bookMapper;
        this.cacheService = cacheService;
    }

    public List<Category> list() {
        List<Category> cached = cacheService.get(CACHE_KEY, new TypeReference<List<Category>>() {
        });
        if (cached != null) {
            return cached;
        }
        List<Category> list = categoryMapper.findAll();
        cacheService.set(CACHE_KEY, list);
        return list;
    }

    public Category create(Category req) {
        Category category = new Category();
        category.setName(Valid.requireText(req.getName(), "分类名称", 2, 20));
        category.setCode(normalizeCode(req.getCode()));
        category.setDescription(limit(req.getDescription(), 200));
        category.setSortOrder(req.getSortOrder() == null ? 0 : req.getSortOrder());

        if (categoryMapper.findByName(category.getName()) != null) {
            throw new BusinessException("分类名称已存在");
        }
        if (categoryMapper.findByCode(category.getCode()) != null) {
            throw new BusinessException("分类编码已存在");
        }
        try {
            categoryMapper.insert(category);
        } catch (DuplicateKeyException e) {
            throw duplicateCategory(e);
        }
        evict(false);
        return categoryMapper.findById(category.getId());
    }

    public Category update(Long id, Category req) {
        Category category = categoryMapper.findById(id);
        if (category == null) {
            throw new BusinessException(404, "分类不存在");
        }
        String name = Valid.requireText(req.getName(), "分类名称", 2, 20);
        String code = normalizeCode(req.getCode());
        Category sameName = categoryMapper.findByName(name);
        if (sameName != null && !sameName.getId().equals(id)) {
            throw new BusinessException("分类名称已存在");
        }
        Category sameCode = categoryMapper.findByCode(code);
        if (sameCode != null && !sameCode.getId().equals(id)) {
            throw new BusinessException("分类编码已存在");
        }
        category.setName(name);
        category.setCode(code);
        category.setDescription(limit(req.getDescription(), 200));
        category.setSortOrder(req.getSortOrder() == null ? 0 : req.getSortOrder());
        try {
            categoryMapper.update(category);
        } catch (DuplicateKeyException e) {
            throw duplicateCategory(e);
        }
        evict(true);
        return categoryMapper.findById(id);
    }

    /**
     * 删除分类：锁定分类行后再统计图书数量并删除，与并发新增图书串行化，
     * 避免校验通过后被并发插入图书引用，导致外键冲突落到通用错误提示。
     */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        Category category = categoryMapper.findByIdForUpdate(id);
        if (category == null) {
            throw new BusinessException(404, "分类不存在");
        }
        long bookCount = bookMapper.countByCategoryId(id);
        if (bookCount > 0) {
            throw new BusinessException("该分类下还有 " + bookCount + " 种图书，无法删除");
        }
        categoryMapper.deleteById(id);
        evict(true);
    }

    private BusinessException duplicateCategory(DuplicateKeyException e) {
        String cause = e.getMostSpecificCause() == null ? "" : String.valueOf(e.getMostSpecificCause().getMessage());
        return new BusinessException(cause.contains("uk_category_code") ? "分类编码已存在" : "分类名称已存在");
    }

    private String normalizeCode(String code) {
        String c = Valid.requireText(code, "分类编码", 2, 20).toUpperCase();
        if (!CODE_PATTERN.matcher(c).matches()) {
            throw new BusinessException("分类编码由 2~20 位大写字母、数字或下划线组成");
        }
        return c;
    }

    private String limit(String text, int max) {
        if (text == null) {
            return null;
        }
        String t = text.trim();
        if (t.length() > max) {
            throw new BusinessException("描述不能超过 " + max + " 个字符");
        }
        return t.isEmpty() ? null : t;
    }

    private void evict(boolean booksAffected) {
        cacheService.evictAfterCommit(() -> {
            cacheService.evict(CACHE_KEY);
            if (booksAffected) {
                cacheService.evictByPrefix("books:");
            }
        });
    }
}
