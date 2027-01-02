package com.example.demo.service.impl;

import java.util.Set;

import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import com.example.demo.mapper.UserMapper;
import com.example.demo.model.User;
import com.example.demo.service.UserService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class UserServiceImpl extends ServiceImpl<UserMapper, User> implements UserService {
    private final PasswordEncoder passwords;

    @Override
    public User getByUsername(String username) {
        return lambdaQuery().eq(User::getUsername, username).one();
    }

    @Override
    public User getByPhone(String phone) {
        // 旧表的手机号没有唯一约束。多个账号共用号码时只能用用户名登录。
        var matches = lambdaQuery().eq(User::getPhone, phone).last("LIMIT 2").list();
        return matches.size() == 1 ? matches.get(0) : null;
    }

    private void validatePassword(String password) {
        if (password.isBlank() || password.length() < 6 || password.length() > 128) {
            throw new IllegalArgumentException("密码应为 6 至 128 个字符，不能全为空格");
        }
    }

    @Override
    public void changePassword(Long id, String currentPassword, String newPassword) {
        validatePassword(newPassword);
        User user = getById(id);
        if (user == null || !passwords.matches(currentPassword, user.getPassword())) {
            throw new IllegalArgumentException("当前密码不正确");
        }
        if (currentPassword.equals(newPassword)) {
            throw new IllegalArgumentException("新密码不能与当前密码相同");
        }
        boolean changed = lambdaUpdate().eq(User::getId, id)
            .eq(User::getPassword, user.getPassword())
            .set(User::getPassword, passwords.encode(newPassword)).update();
        if (!changed) throw new IllegalArgumentException("账号信息已变更，请重新登录");
    }

    @Override
    public void createUser(String username, String password, String phone, String role) {
        String name = username.strip();
        String normalizedPhone = phone == null ? null : phone.strip();
        if (name.isEmpty() || name.length() > 50 || UserService.isPhone(name)) {
            throw new IllegalArgumentException("用户名应为 1 至 50 个字符，不能使用手机号作为用户名");
        }
        if (!Set.of("USER", "ADMIN").contains(role)
                || ("admin".equalsIgnoreCase(name) && !"ADMIN".equals(role))) {
            throw new IllegalArgumentException("用户名或角色不可用");
        }
        validatePassword(password);
        if (normalizedPhone != null && !UserService.isPhone(normalizedPhone)) {
            throw new IllegalArgumentException("请输入正确的 11 位手机号");
        }
        String duplicate = "用户名或手机号已被使用";
        if (lambdaQuery().eq(User::getUsername, name)
                .or(normalizedPhone != null, query -> query.eq(User::getPhone, normalizedPhone)).exists()) {
            throw new IllegalArgumentException(duplicate);
        }
        try {
            save(new User(name, passwords.encode(password), role, normalizedPhone));
        } catch (DuplicateKeyException e) {
            throw new IllegalArgumentException(duplicate);
        }
    }
}
