package com.pharmasmart.controller;

import com.pharmasmart.dto.CategoryForm;
import com.pharmasmart.exception.BusinessRuleException;
import com.pharmasmart.service.CategoryService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/categories")
public class CategoryController {
    private final CategoryService service;

    public CategoryController(CategoryService service) { this.service = service; }

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("page", service.search(q, page));
        model.addAttribute("q", q);
        return "categories/list";
    }

    @GetMapping("/new")
    @PreAuthorize("hasAnyRole('ADMIN','INVENTORY_MANAGER')")
    public String create(Model model) {
        model.addAttribute("form", new CategoryForm());
        return "categories/form";
    }

    @GetMapping("/{id}/edit")
    @PreAuthorize("hasAnyRole('ADMIN','INVENTORY_MANAGER')")
    public String edit(@PathVariable Long id, Model model) {
        model.addAttribute("form", service.toForm(id));
        return "categories/form";
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','INVENTORY_MANAGER')")
    public String save(@Valid @ModelAttribute("form") CategoryForm form, BindingResult result, RedirectAttributes ra) {
        if (result.hasErrors()) { return "categories/form"; }
        service.save(form);
        ra.addFlashAttribute("successMessage", "Category saved.");
        return "redirect:/categories";
    }

    @PostMapping("/{id}/toggle")
    @PreAuthorize("hasAnyRole('ADMIN','INVENTORY_MANAGER')")
    public String toggle(@PathVariable Long id, RedirectAttributes ra) {
        service.toggleStatus(id);
        ra.addFlashAttribute("successMessage", "Status updated.");
        return "redirect:/categories";
    }
}
