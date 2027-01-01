package com.example.demo.security;

import java.util.List;

import org.springframework.security.core.authority.SimpleGrantedAuthority;

import com.example.demo.model.User;

public final class PlayerPrincipal extends org.springframework.security.core.userdetails.User {
    private final Long id;

    public PlayerPrincipal(User user) {
        super(user.getUsername(), user.getPassword(), user.getEnabled(), true, true, true,
              List.of(new SimpleGrantedAuthority("ROLE_" + user.getRole())));
        id = user.getId();
    }

    public Long getId() {
        return id;
    }

    public boolean isAdmin() {
        return getAuthorities().contains(new SimpleGrantedAuthority("ROLE_ADMIN"));
    }
}
