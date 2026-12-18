package com.pharmasmart.controller;

import com.pharmasmart.dto.SupplierForm;
import com.pharmasmart.exception.BusinessRuleException;
import com.pharmasmart.service.SupplierService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/suppliers")
public class SupplierController {
    private final SupplierService service;

    public SupplierController(SupplierService service) { this.service = service; }

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("page", service.search(q, page));
        model.addAttribute("q", q);
        return "suppliers/list";
    }

    @GetMapping("/new")
    @PreAuthorize("hasAnyRole('ADMIN','INVENTORY_MANAGER')")
    public String create(Model model) {
        model.addAttribute("form", new SupplierForm());
        return "suppliers/form";
    }

    @GetMapping("/{id}/edit")
    @PreAuthorize("hasAnyRole('ADMIN','INVENTORY_MANAGER')")
    public String edit(@PathVariable Long id, Model model) {
        model.addAttribute("form", service.toForm(id));
        return "suppliers/form";
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','INVENTORY_MANAGER')")
    public String save(@Valid @ModelAttribute("form") SupplierForm form, BindingResult result, RedirectAttributes ra) {
        if (result.hasErrors()) { return "suppliers/form"; }
        service.save(form);
        ra.addFlashAttribute("successMessage", "Supplier saved.");
        return "redirect:/suppliers";
    }

    @PostMapping("/{id}/toggle")
    @PreAuthorize("hasAnyRole('ADMIN','INVENTORY_MANAGER')")
    public String toggle(@PathVariable Long id, RedirectAttributes ra) {
        service.toggleStatus(id);
        ra.addFlashAttribute("successMessage", "Status updated.");
        return "redirect:/suppliers";
    }
}
