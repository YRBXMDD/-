package com.zhiyue.library.mapper;

import com.zhiyue.library.entity.User;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface UserMapper {

    User findByUsername(@Param("username") String username);

    User findById(@Param("id") Long id);

    /** 事务内锁定用户行（SELECT ... FOR UPDATE），用于串行化同一用户的借阅校验，防止并发超借 / 重复借阅 */
    User findByIdForUpdate(@Param("id") Long id);

    List<User> findPage(@Param("keyword") String keyword,
                        @Param("role") String role,
                        @Param("status") Integer status,
                        @Param("offset") int offset,
                        @Param("size") int size);

    long countPage(@Param("keyword") String keyword,
                   @Param("role") String role,
                   @Param("status") Integer status);

    int insert(User user);

    int update(User user);

    int updateProfile(User user);

    int updatePassword(@Param("id") Long id, @Param("password") String password);

    int deleteById(@Param("id") Long id);

    long countAll();
}
