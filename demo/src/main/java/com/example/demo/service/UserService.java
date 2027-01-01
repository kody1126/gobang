package com.example.demo.service;

import com.baomidou.mybatisplus.spring.service.IService;
import com.example.demo.model.User;

public interface UserService extends IService<User> {
    static boolean isPhone(String text) {
        return text != null && text.matches("1[3-9]\\d{9}");
    }

    User getByUsername(String username);

    User getByPhone(String phone);

    void changePassword(Long id, String currentPassword, String newPassword);

    void createUser(String username, String password, String phone, String role);
}
