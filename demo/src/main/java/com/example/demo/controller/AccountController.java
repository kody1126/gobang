package com.example.demo.controller;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.demo.security.PlayerPrincipal;
import com.example.demo.service.UserService;

import lombok.RequiredArgsConstructor;

@Controller
@RequiredArgsConstructor
public class AccountController {
    private final UserService users;
    private final SessionRegistry sessions;

    @GetMapping("/account/password")
    public String passwordPage() {
        return "password";
    }

    @PostMapping("/account/password")
    public String changePassword(@AuthenticationPrincipal PlayerPrincipal player,
                                 @RequestParam String currentPassword, @RequestParam String newPassword,
                                 @RequestParam String confirmation, RedirectAttributes flash,
                                 HttpServletRequest request) throws ServletException {
        if (!newPassword.equals(confirmation)) {
            flash.addFlashAttribute("error", "两次输入的新密码不一致");
            return "redirect:/account/password";
        }
        try {
            users.changePassword(player.getId(), currentPassword, newPassword);
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
            return "redirect:/account/password";
        }
        HttpSession currentSession = request.getSession(false);
        String currentSessionId = currentSession == null ? null : currentSession.getId();
        sessions.getAllSessions(player, false).stream()
            .filter(info -> !info.getSessionId().equals(currentSessionId))
            .forEach(SessionInformation::expireNow);
        if (currentSessionId != null) {
            sessions.removeSessionInformation(currentSessionId);
        }
        request.logout();
        return "redirect:/login?changed";
    }
}
