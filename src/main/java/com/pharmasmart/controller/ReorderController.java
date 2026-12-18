package com.pharmasmart.controller;

import com.pharmasmart.security.CurrentUser;
import com.pharmasmart.service.StockAlertService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/inventory/reorder")
public class ReorderController {
    private final StockAlertService service;

    public ReorderController(StockAlertService service) { this.service = service; }

    @GetMapping
    @Transactional(readOnly = true)
    public String list(@RequestParam(defaultValue = "0") int page, Model model) { model.addAttribute("page", service.suggestions(page)); return "inventory/reorder"; }

    @PostMapping("/generate")
    @PreAuthorize("hasAnyRole('ADMIN','INVENTORY_MANAGER')")
    public String generate(RedirectAttributes ra) {
        ra.addFlashAttribute("successMessage", service.generateReorderSuggestions() + " new suggestion(s) created.");
        return "redirect:/inventory/reorder";
    }

    @PostMapping("/{id}/dismiss")
    @PreAuthorize("hasAnyRole('ADMIN','INVENTORY_MANAGER')")
    public String dismiss(@PathVariable Long id) { service.dismiss(id, CurrentUser.id()); return "redirect:/inventory/reorder"; }
}
