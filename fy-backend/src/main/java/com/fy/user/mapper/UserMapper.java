package com.fy.user.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fy.user.entity.User;
import org.apache.ibatis.annotations.Mapper;

/**
 * 用户 Mapper
 * 继承 BaseMapper 后自动拥有：insert / deleteById / updateById / selectById / selectList 等方法
 */
@Mapper
public interface UserMapper extends BaseMapper<User> {
}
