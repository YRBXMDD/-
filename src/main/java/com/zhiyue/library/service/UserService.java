package com.zhiyue.library.service;

import com.zhiyue.library.common.BusinessException;
import com.zhiyue.library.common.PageResult;
import com.zhiyue.library.common.PageUtils;
import com.zhiyue.library.dto.UserSaveRequest;
import com.zhiyue.library.entity.User;
import com.zhiyue.library.mapper.BorrowMapper;
import com.zhiyue.library.mapper.UserMapper;
import com.zhiyue.library.util.UserContext;
import com.zhiyue.library.util.Valid;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Set;

/**
 * 用户管理（管理员）
 */
@Service
public class UserService {

    private static final Set<String> ROLES = Set.of("ADMIN", "READER");

    private final UserMapper userMapper;
    private final BorrowMapper borrowMapper;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserMapper userMapper, BorrowMapper borrowMapper, PasswordEncoder passwordEncoder) {
        this.userMapper = userMapper;
        this.borrowMapper = borrowMapper;
        this.passwordEncoder = passwordEncoder;
    }

    public PageResult<User> page(String keyword, String role, Integer status, Integer page, Integer size) {
        int p = PageUtils.page(page);
        int s = PageUtils.size(size);
        String kw = keyword == null ? null : keyword.trim();
        String r = role == null || role.isBlank() ? null : role;
        long total = userMapper.countPage(kw, r, status);
        List<User> list = total == 0 ? List.of()
                : userMapper.findPage(kw, r, status, PageUtils.offset(p, s), s);
        list.forEach(u -> u.setPassword(null));
        return PageResult.of(total, p, s, list);
    }

    public User create(UserSaveRequest req) {
        if (req == null) {
            throw new BusinessException("请求内容不能为空");
        }
        String username = Valid.username(req.getUsername());
        String password = Valid.password(req.getPassword());
        String realName = Valid.requireText(req.getRealName(), "姓名", 2, 20);
        String phone = Valid.optionalPhone(req.getPhone());
        String email = Valid.optionalEmail(req.getEmail());
        String role = normalizeRole(req.getRole());
        Integer status = normalizeStatus(req.getStatus(), 1);

        if (userMapper.findByUsername(username) != null) {
            throw new BusinessException("用户名已存在");
        }
        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(password));
        user.setRealName(realName);
        user.setPhone(phone);
        user.setEmail(email);
        user.setRole(role);
        user.setStatus(status);
        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException e) {
            throw new BusinessException("用户名已存在");
        }
        return userMapper.findById(user.getId());
    }

    public User update(Long id, UserSaveRequest req) {
        if (req == null) {
            throw new BusinessException("请求内容不能为空");
        }
        User existing = userMapper.findById(id);
        if (existing == null) {
            throw new BusinessException(404, "用户不存在");
        }
        String realName = Valid.requireText(req.getRealName(), "姓名", 2, 20);
        String phone = Valid.optionalPhone(req.getPhone());
        String email = Valid.optionalEmail(req.getEmail());
        String role = req.getRole() == null ? existing.getRole() : normalizeRole(req.getRole());
        Integer status = normalizeStatus(req.getStatus(), existing.getStatus());

        if (id.equals(UserContext.userId())) {
            if (!existing.getRole().equals(role)) {
                throw new BusinessException("不能修改当前登录账号的角色");
            }
            if (!existing.getStatus().equals(status)) {
                throw new BusinessException("不能禁用当前登录账号");
            }
        }
        if ("ADMIN".equals(existing.getRole())
                && (!"ADMIN".equals(role) || status == null || status != 1)
                && userMapper.countEnabledByRole("ADMIN") <= 1) {
            throw new BusinessException("系统至少需要保留一名启用状态的管理员");
        }

        existing.setRealName(realName);
        existing.setPhone(phone);
        existing.setEmail(email);
        existing.setRole(role);
        existing.setStatus(status);
        userMapper.update(existing);
        return userMapper.findById(id);
    }

    /**
     * 删除用户：锁定用户行后再统计借阅记录并删除，与并发借阅（同样 FOR UPDATE 锁用户行）串行化，
     * 避免“校验时无借阅、删除时刚好新增借阅记录”导致外键冲突落到通用错误提示。
     */
    @Transactional(rollbackFor = Exception.class)
    public void delete(Long id) {
        User existing = userMapper.findByIdForUpdate(id);
        if (existing == null) {
            throw new BusinessException(404, "用户不存在");
        }
        if (id.equals(UserContext.userId())) {
            throw new BusinessException("不能删除当前登录账号");
        }
        if (borrowMapper.countByUser(id) > 0) {
            throw new BusinessException("该用户存在借阅记录，无法删除，建议改为禁用账号");
        }
        if (userMapper.countReferences(id) > 0) {
            throw new BusinessException("该用户存在缴费单、预约或消息记录，无法删除，建议改为禁用账号");
        }
        userMapper.deleteById(id);
    }

    public void resetPassword(Long id, String newPassword) {
        User existing = userMapper.findById(id);
        if (existing == null) {
            throw new BusinessException(404, "用户不存在");
        }
        String pwd = Valid.password(newPassword);
        userMapper.updatePassword(id, passwordEncoder.encode(pwd));
    }

    private String normalizeRole(String role) {
        String r = role == null ? "READER" : role.trim().toUpperCase();
        if (!ROLES.contains(r)) {
            throw new BusinessException("角色只能为 ADMIN 或 READER");
        }
        return r;
    }

    /** 状态仅允许 0（禁用）/ 1（启用），避免 status=2 之类的非法值被静默当作启用 */
    private Integer normalizeStatus(Integer status, Integer defaultValue) {
        if (status == null) {
            return defaultValue;
        }
        if (status != 0 && status != 1) {
            throw new BusinessException("状态只能为 0（禁用）或 1（启用）");
        }
        return status;
    }
}
