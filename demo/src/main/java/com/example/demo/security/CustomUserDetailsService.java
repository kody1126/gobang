package com.example.demo.security;

import org.springframework.security.authentication.AuthenticationServiceException;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsPasswordService;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;

import com.example.demo.model.User;
import com.example.demo.service.UserService;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CustomUserDetailsService implements UserDetailsService, UserDetailsPasswordService {

    private final UserService users;

    @Override
    public UserDetails loadUserByUsername(String login) {
        String key = login == null ? "" : login.strip();
        User user = UserService.isPhone(key) ? users.getByPhone(key) : users.getByUsername(key);
        if (user == null) {
            throw new UsernameNotFoundException("用户不存在");
        }
        return new PlayerPrincipal(user);
    }

    @Override
    public UserDetails updatePassword(UserDetails current, String encodedPassword) {
        Long id = ((PlayerPrincipal) current).getId();
        boolean updated = users.lambdaUpdate()
            .eq(User::getId, id)
            .eq(User::getPassword, current.getPassword())
            .set(User::getPassword, encodedPassword)
            .update();
        User refreshed = updated ? users.getById(id) : null;
        if (refreshed == null) {
            throw new AuthenticationServiceException("账号已变更，请重新登录");
        }
        return new PlayerPrincipal(refreshed);
    }
}
