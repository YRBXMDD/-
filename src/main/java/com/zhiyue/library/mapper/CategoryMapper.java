package com.zhiyue.library.mapper;

import com.zhiyue.library.entity.Category;
import org.apache.ibatis.annotations.Param;

import java.util.List;

public interface CategoryMapper {

    List<Category> findAll();

    Category findById(@Param("id") Long id);

    Category findByName(@Param("name") String name);

    Category findByCode(@Param("code") String code);

    int insert(Category category);

    int update(Category category);

    int deleteById(@Param("id") Long id);
}
