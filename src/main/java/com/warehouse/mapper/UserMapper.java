package com.warehouse.mapper;

import com.warehouse.entity.User;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

// 使用 @Param 注解 指定参数名称防止参数名可能会被擦除等问题
@Mapper
public interface UserMapper {
    User findByUsername(@Param("username") String username);

    List<User> findAll();

    int insert(User user);

    User findById(@Param("id") Long id);

    int update(User user);


    int updateStatus(@Param("id") Long id, @Param("status") Integer status);
}
