package com.zhiyue.library.service;

import com.zhiyue.library.common.BusinessException;
import com.zhiyue.library.dto.UserSaveRequest;
import com.zhiyue.library.entity.User;
import com.zhiyue.library.mapper.BorrowMapper;
import com.zhiyue.library.mapper.UserMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class UserServiceTest {

    private UserMapper userMapper;
    private UserService service;
    private User operator;

    @BeforeEach
    void setUp() {
        userMapper = mock(UserMapper.class);
        BorrowMapper borrowMapper = mock(BorrowMapper.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        service = new UserService(userMapper, borrowMapper, passwordEncoder);
        operator = new User();
        operator.setId(1L);
        operator.setUsername("admin");
        operator.setRole("ADMIN");
        operator.setStatus(1);
        com.zhiyue.library.util.UserContext.set(operator);
    }

    @AfterEach
    void tearDown() {
        com.zhiyue.library.util.UserContext.clear();
    }

    private User existing(long id, String role, int status) {
        User user = new User();
        user.setId(id);
        user.setUsername("u" + id);
        user.setRealName("张三");
        user.setPhone("13800138000");
        user.setEmail("a@b.com");
        user.setRole(role);
        user.setStatus(status);
        return user;
    }

    @Test
    void updateCanClearPhoneAndEmail() {
        when(userMapper.findById(5L)).thenReturn(existing(5L, "READER", 1));
        UserSaveRequest req = new UserSaveRequest();
        req.setRealName("李四");
        req.setPhone("  ");
        req.setEmail("");
        req.setRole("READER");
        req.setStatus(1);

        service.update(5L, req);

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userMapper).update(captor.capture());
        assertNull(captor.getValue().getPhone());
        assertNull(captor.getValue().getEmail());
        assertEquals("李四", captor.getValue().getRealName());
    }

    @Test
    void rejectsDisablingLastEnabledAdminEvenIfOtherAdminIsDisabled() {
        when(userMapper.findById(2L)).thenReturn(existing(2L, "ADMIN", 1));
        when(userMapper.countEnabledByRole("ADMIN")).thenReturn(1L);
        UserSaveRequest req = new UserSaveRequest();
        req.setRealName("管理员乙");
        req.setRole("ADMIN");
        req.setStatus(0);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.update(2L, req));

        assertTrue(ex.getMessage().contains("至少需要保留一名启用状态的管理员"));
        verify(userMapper, never()).update(any());
    }

    @Test
    void allowsDisablingAdminWhenAnotherEnabledAdminExists() {
        when(userMapper.findById(2L)).thenReturn(existing(2L, "ADMIN", 1));
        when(userMapper.countEnabledByRole("ADMIN")).thenReturn(2L);
        UserSaveRequest req = new UserSaveRequest();
        req.setRealName("管理员乙");
        req.setRole("ADMIN");
        req.setStatus(0);

        service.update(2L, req);

        verify(userMapper).update(any());
    }

    @Test
    void rejectsIllegalStatusValue() {
        when(userMapper.findById(5L)).thenReturn(existing(5L, "READER", 1));
        UserSaveRequest req = new UserSaveRequest();
        req.setRealName("李四");
        req.setRole("READER");
        req.setStatus(2);

        BusinessException ex = assertThrows(BusinessException.class, () -> service.update(5L, req));
        assertTrue(ex.getMessage().contains("状态只能为"));
    }
}
