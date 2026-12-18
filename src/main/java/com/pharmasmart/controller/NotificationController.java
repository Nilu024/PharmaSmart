package com.pharmasmart.controller;

import com.pharmasmart.security.CurrentUser;
import com.pharmasmart.service.NotificationService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/notifications")
public class NotificationController {
    private final NotificationService service;

    public NotificationController(NotificationService service) { this.service = service; }

    @GetMapping
    public String list(@RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("page", service.forUser(CurrentUser.id(), page));
        return "notifications/list";
    }

    @PostMapping("/{id}/read")
    public String read(@PathVariable Long id) { service.markRead(id, CurrentUser.id()); return "redirect:/notifications"; }

    @PostMapping("/read-all")
    public String readAll() { service.markAllRead(CurrentUser.id()); return "redirect:/notifications"; }
}
