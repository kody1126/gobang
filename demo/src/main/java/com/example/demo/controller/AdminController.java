package com.example.demo.controller;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.core.session.SessionInformation;
import org.springframework.security.core.session.SessionRegistry;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import com.example.demo.model.User;
import com.example.demo.security.PlayerPrincipal;
import com.example.demo.service.GameRecordService;
import com.example.demo.service.GameStateService;
import com.example.demo.service.UserService;

import lombok.RequiredArgsConstructor;

@Controller
@RequestMapping("/admin")
@RequiredArgsConstructor
public class AdminController {
    private final GameRecordService records;
    private final GameStateService games;
    private final UserService users;
    private final SessionRegistry sessions;

    @GetMapping("/dashboard")
    public String showDashboard(Model model) {
        model.addAttribute("gameRecords", records.getAllRecordsWithUsername());
        return "admin/dashboard";
    }

    @GetMapping("/users")
    public String showUsers(Model model) {
        model.addAttribute("users", users.list());
        return "admin/users";
    }

    @PostMapping("/users/add")
    public String addUser(@RequestParam String username, @RequestParam String password,
                          @RequestParam(defaultValue = "") String phone,
                          @RequestParam(defaultValue = "USER") String role, RedirectAttributes flash) {
        try {
            users.createUser(username, password, phone.isBlank() ? null : phone, role);
            flash.addFlashAttribute("success", "用户添加成功");
        } catch (IllegalArgumentException e) {
            flash.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/admin/users";
    }

    @PostMapping("/users/{id}/toggle")
    public String toggleUserStatus(@PathVariable Long id, RedirectAttributes flash) {
        User user = users.getById(id);
        if (user == null || "ADMIN".equals(user.getRole())) {
            flash.addFlashAttribute("error", "用户不存在或为管理员");
        } else {
            boolean enabled = !user.getEnabled();
            users.lambdaUpdate().eq(User::getId, id).set(User::getEnabled, enabled).update();
            if (!enabled) {
                expireSessions(user);
                games.onAccountDisabled(id);
            }
            flash.addFlashAttribute("success", enabled ? "用户已启用" : "用户已禁用");
        }
        return "redirect:/admin/users";
    }

    @PostMapping("/users/{id}/delete")
    public String deleteUser(@PathVariable Long id, RedirectAttributes flash) {
        User user = users.getById(id);
        if (user == null || "ADMIN".equals(user.getRole())) {
            flash.addFlashAttribute("error", "用户不存在或为管理员");
        } else {
            try {
                users.removeById(id);
                expireSessions(user);
                games.onAccountDeleted(id);
                flash.addFlashAttribute("success", "用户已删除");
            } catch (DataIntegrityViolationException e) {
                flash.addFlashAttribute("error", "该用户仍有存档。请先处理存档，或改为禁用用户。");
            }
        }
        return "redirect:/admin/users";
    }

    private void expireSessions(User user) {
        sessions.getAllSessions(new PlayerPrincipal(user), false).forEach(SessionInformation::expireNow);
    }
}
