package com.zhiyue.library.service;

import com.zhiyue.library.common.BusinessException;
import com.zhiyue.library.dto.PasswordUpdateRequest;
import com.zhiyue.library.dto.ProfileUpdateRequest;
import com.zhiyue.library.dto.RegisterRequest;
import com.zhiyue.library.entity.User;
import com.zhiyue.library.mapper.UserMapper;
import com.zhiyue.library.util.Valid;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

/**
 * 认证相关业务：注册、登录、个人资料、修改密码
 */
@Service
public class AuthService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final LoginAttemptService loginAttemptService;

    public AuthService(UserMapper userMapper, PasswordEncoder passwordEncoder,
                       LoginAttemptService loginAttemptService) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.loginAttemptService = loginAttemptService;
    }

    /** 注册：默认角色为 READER，密码使用 BCrypt 加密存储 */
    public User register(RegisterRequest req) {
        if (req == null) {
            throw new BusinessException("请求内容不能为空");
        }
        String username = Valid.username(req.getUsername());
        String password = Valid.password(req.getPassword());
        Valid.check(req.getConfirmPassword() != null && password.equals(req.getConfirmPassword()),
                "两次输入的密码不一致");
        String realName = Valid.requireText(req.getRealName(), "姓名", 2, 20);
        String phone = Valid.optionalPhone(req.getPhone());
        String email = Valid.optionalEmail(req.getEmail());

        if (userMapper.findByUsername(username) != null) {
            throw new BusinessException("用户名已被注册，请更换一个");
        }

        User user = new User();
        user.setUsername(username);
        user.setPassword(passwordEncoder.encode(password));
        user.setRealName(realName);
        user.setPhone(phone);
        user.setEmail(email);
        user.setRole("READER");
        user.setStatus(1);
        try {
            userMapper.insert(user);
        } catch (DuplicateKeyException e) {
            throw new BusinessException("用户名已被注册，请更换一个");
        }
        user.setPassword(null);
        return userMapper.findById(user.getId());
    }

    /**
     * 登录校验：用户名/密码错误统一提示，不暴露账号是否存在；被禁用账号禁止登录；
     * 同一用户名 + IP 连续失败达到上限后锁定一段时间，防止暴力猜解。
     */
    public User login(String username, String rawPassword, String clientIp) {
        if (username == null || username.trim().isEmpty() || rawPassword == null || rawPassword.isEmpty()) {
            throw new BusinessException("请输入用户名和密码");
        }
        String uname = username.trim();
        loginAttemptService.checkAllowed(uname, clientIp);
        User user = userMapper.findByUsername(uname);
        if (user == null || !passwordEncoder.matches(rawPassword, user.getPassword())) {
            loginAttemptService.recordFailure(uname, clientIp);
            throw new BusinessException("用户名或密码错误");
        }
        if (user.getStatus() == null || user.getStatus() != 1) {
            loginAttemptService.recordFailure(uname, clientIp);
            throw new BusinessException("账号已被禁用，请联系管理员");
        }
        loginAttemptService.reset(uname, clientIp);
        user.setPassword(null);
        return user;
    }

    /** 获取密码哈希快照：登录时绑定到会话，密码变更后由拦截器使旧会话失效（避免 Controller 直接访问 Mapper） */
    public String passwordHash(Long userId) {
        User user = userMapper.findById(userId);
        return user == null ? null : user.getPassword();
    }

    public User getById(Long userId) {
        User user = userMapper.findById(userId);
        if (user == null) {
            throw new BusinessException(404, "用户不存在");
        }
        user.setPassword(null);
        return user;
    }

    public User updateProfile(Long userId, ProfileUpdateRequest req) {
        if (req == null) {
            throw new BusinessException("请求内容不能为空");
        }
        User user = getById(userId);
        user.setRealName(Valid.requireText(req.getRealName(), "姓名", 2, 20));
        user.setPhone(Valid.optionalPhone(req.getPhone()));
        user.setEmail(Valid.optionalEmail(req.getEmail()));
        userMapper.updateProfile(user);
        return getById(userId);
    }

    public void changePassword(Long userId, PasswordUpdateRequest req) {
        if (req == null) {
            throw new BusinessException("请求内容不能为空");
        }
        User user = userMapper.findById(userId);
        if (user == null) {
            throw new BusinessException(404, "用户不存在");
        }
        Valid.notBlank(req.getOldPassword(), "原密码");
        Valid.password(req.getNewPassword());
        if (!passwordEncoder.matches(req.getOldPassword(), user.getPassword())) {
            throw new BusinessException("原密码不正确");
        }
        if (req.getNewPassword().equals(req.getOldPassword())) {
            throw new BusinessException("新密码不能与原密码相同");
        }
        Valid.check(req.getConfirmPassword() != null && req.getNewPassword().equals(req.getConfirmPassword()),
                "两次输入的新密码不一致");
        userMapper.updatePassword(userId, passwordEncoder.encode(req.getNewPassword()));
    }
}
