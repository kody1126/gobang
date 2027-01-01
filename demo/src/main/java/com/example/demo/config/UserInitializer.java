package com.example.demo.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import com.example.demo.service.UserService;

import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class UserInitializer implements CommandLineRunner {
    private final UserService users;

    @Value("${gobang.admin-password}")
    private String adminPassword;

    @Override
    public void run(String... args) {
        if (!adminPassword.isBlank() && users.getByUsername("admin") == null) {
            users.createUser("admin", adminPassword, null, "ADMIN");
        }
    }
}
