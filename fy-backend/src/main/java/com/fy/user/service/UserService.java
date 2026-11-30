package com.fy.user.service;

import cn.hutool.core.util.RandomUtil;
import cn.hutool.crypto.digest.BCrypt;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fy.common.exception.BizException;
import com.fy.common.util.CacheTtl;
import com.fy.user.entity.User;
import com.fy.user.mapper.UserMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;

/**
 * 用户服务
 * 演示 Redis 在单体架构中的典型用法：验证码、用户缓存
 */
@Slf4j
@Service
public class UserService {

    @Autowired
    private UserMapper userMapper;

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    /** 限流计数用纯字符串模板：INCR 直接操作数值，不经过 JSON 序列化 */
    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    private static final String SMS_CODE_KEY = "sms:code:";
    private static final String SMS_LIMIT_KEY = "sms:limit:";
    private static final String USER_CACHE_KEY = "user:info:";
    /** 同一手机号发送验证码的最小间隔（秒） */
    private static final int SMS_LIMIT_SECONDS = 60;
    /** 管理员重置密码后的默认密码 */
    public static final String DEFAULT_PASSWORD = "123456";

    /**
     * 用户总数（管理端统计用）
     */
    public long countAll() {
        Long total = userMapper.selectCount(null);
        return total == null ? 0 : total;
    }

    /**
     * 按昵称/手机号模糊搜索用户 ID（管理端订单筛选用）
     */
    public List<Long> searchIdsByKeyword(String keyword) {
        List<User> users = userMapper.selectList(new LambdaQueryWrapper<User>()
                .like(User::getNickname, keyword)
                .or()
                .like(User::getPhone, keyword));
        return users.stream().map(User::getId).collect(Collectors.toList());
    }

    /**
     * 发送手机验证码（Redis 存储，5 分钟过期）
     * 同一手机号 60 秒内只能发送一次（INCR + EXPIRE 限流）
     */
    public void sendSmsCode(String phone) {
        String limitKey = SMS_LIMIT_KEY + phone;
        Long count = stringRedisTemplate.opsForValue().increment(limitKey);
        if (count != null && count == 1L) {
            // 第一次计数时设置过期时间，60 秒后 key 自动消失
            stringRedisTemplate.expire(limitKey, SMS_LIMIT_SECONDS, TimeUnit.SECONDS);
        }
        if (count != null && count > 1) {
            throw new BizException("发送过于频繁，请 " + SMS_LIMIT_SECONDS + " 秒后重试");
        }

        String code = RandomUtil.randomNumbers(6);
        redisTemplate.opsForValue().set(SMS_CODE_KEY + phone, code, 5, TimeUnit.MINUTES);
        // 实际项目这里调用短信服务商，开发阶段只打印日志
        log.info("发送验证码到 {}：{}", phone, code);
    }

    /**
     * 手机号 + 验证码注册
     */
    public void register(String phone, String code, String password) {
        // 1. 校验验证码
        String cachedCode = (String) redisTemplate.opsForValue().get(SMS_CODE_KEY + phone);
        if (cachedCode == null || !cachedCode.equals(code)) {
            throw new BizException("验证码错误或已过期");
        }

        // 2. 校验手机号是否已注册
        Long count = userMapper.selectCount(
                new LambdaQueryWrapper<User>().eq(User::getPhone, phone));
        if (count > 0) {
            throw new BizException("手机号已注册");
        }

        // 3. 保存用户（默认角色：学员）
        User user = new User();
        user.setPhone(phone);
        user.setUsername(phone);
        user.setNickname("用户" + phone.substring(7));
        user.setPassword(BCrypt.hashpw(password));
        user.setRole(2);
        user.setStatus(1);
        userMapper.insert(user);

        // 4. 删除验证码
        redisTemplate.delete(SMS_CODE_KEY + phone);
    }

    /**
     * 查询用户详情（带缓存）
     */
    public User getById(Long id) {
        String key = USER_CACHE_KEY + id;

        // 1. 先查缓存
        User cached = (User) redisTemplate.opsForValue().get(key);
        if (cached != null) {
            return cached;
        }

        // 2. 缓存未命中查数据库
        User user = userMapper.selectById(id);
        if (user == null) {
            throw new BizException("用户不存在");
        }

        // 3. 写入缓存（30 分钟 ±5 分钟随机，避免大批 key 同时失效）
        redisTemplate.opsForValue().set(key, user,
                CacheTtl.withJitter(30 * 60, 5 * 60), TimeUnit.SECONDS);
        return user;
    }

    /**
     * 更新用户信息（更新后清除缓存）
     */
    public void updateUser(User user) {
        userMapper.updateById(user);
        // 删除缓存，下次查询时重新加载
        redisTemplate.delete(USER_CACHE_KEY + user.getId());
    }

    /**
     * 密码登录（手机号 + 密码）
     * 成功返回用户信息（不含密码），方便前端拿到 role 做权限控制
     */
    public User login(String phone, String password) {
        User user = userMapper.selectOne(
                new LambdaQueryWrapper<User>().eq(User::getPhone, phone));
        if (user == null) {
            throw new BizException("用户不存在");
        }
        if (user.getStatus() != null && user.getStatus() == 0) {
            throw new BizException("账号已被禁用");
        }
        if (!BCrypt.checkpw(password, user.getPassword())) {
            throw new BizException("密码错误");
        }
        // 脱敏：不把密码返回给前端
        user.setPassword(null);
        return user;
    }

    /**
     * 修改密码（需要验证码 + 新密码）
     */
    public void changePassword(Long userId, String phone, String code, String newPassword) {
        // 1. 校验验证码
        String cachedCode = (String) redisTemplate.opsForValue().get(SMS_CODE_KEY + phone);
        if (cachedCode == null || !cachedCode.equals(code)) {
            throw new BizException("验证码错误或已过期");
        }

        // 2. 校验用户
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException("用户不存在");
        }
        if (!user.getPhone().equals(phone)) {
            throw new BizException("手机号与用户不匹配");
        }

        // 3. 更新密码
        User update = new User();
        update.setId(userId);
        update.setPassword(BCrypt.hashpw(newPassword));
        userMapper.updateById(update);

        // 4. 删验证码 + 删缓存
        redisTemplate.delete(SMS_CODE_KEY + phone);
        redisTemplate.delete(USER_CACHE_KEY + userId);
    }

    /**
     * 修改用户状态（管理员用，0-禁用 1-启用）
     */
    public void updateStatus(Long userId, Integer status) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException("用户不存在");
        }
        User update = new User();
        update.setId(userId);
        update.setStatus(status);
        userMapper.updateById(update);
        redisTemplate.delete(USER_CACHE_KEY + userId);
    }

    /**
     * 设置用户角色（超级管理员用，如任命运营）
     */
    public void setRole(Long userId, Integer role) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException("用户不存在");
        }
        User update = new User();
        update.setId(userId);
        update.setRole(role);
        userMapper.updateById(update);
        redisTemplate.delete(USER_CACHE_KEY + userId);
    }

    /**
     * 管理员重置用户密码为默认密码（123456）
     * 返回重置后的明文密码，方便管理员告知用户
     */
    public String resetPassword(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw new BizException("用户不存在");
        }
        User update = new User();
        update.setId(userId);
        update.setPassword(BCrypt.hashpw(DEFAULT_PASSWORD));
        userMapper.updateById(update);
        // 清除缓存，下次查询重新加载
        redisTemplate.delete(USER_CACHE_KEY + userId);
        return DEFAULT_PASSWORD;
    }

    /**
     * 分页查用户列表（管理员用）
     */
    public com.baomidou.mybatisplus.extension.plugins.pagination.Page<User> pageUsers(int pageNum, int pageSize, Integer role) {
        com.baomidou.mybatisplus.extension.plugins.pagination.Page<User> page =
                new com.baomidou.mybatisplus.extension.plugins.pagination.Page<>(pageNum, pageSize);
        LambdaQueryWrapper<User> wrapper = new LambdaQueryWrapper<>();
        if (role != null) {
            wrapper.eq(User::getRole, role);
        }
        wrapper.orderByDesc(User::getCreateTime);
        return userMapper.selectPage(page, wrapper);
    }

    /**
     * 批量按 ID 查询用户，返回 id → User 映射（管理端列表填充下单人信息用）
     */
    public Map<Long, User> getMapByIds(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        List<User> users = userMapper.selectBatchIds(ids);
        return users.stream().collect(Collectors.toMap(User::getId, u -> u, (a, b) -> a));
    }
}
