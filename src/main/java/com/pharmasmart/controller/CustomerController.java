package com.pharmasmart.controller;

import com.pharmasmart.dto.CustomerForm;
import com.pharmasmart.exception.BusinessRuleException;
import com.pharmasmart.service.CustomerService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/customers")
public class CustomerController {
    private final CustomerService service;

    public CustomerController(CustomerService service) { this.service = service; }

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("page", service.search(q, page));
        model.addAttribute("q", q);
        return "customers/list";
    }

    @GetMapping("/new")
    @PreAuthorize("hasAnyRole('ADMIN','PHARMACIST','CASHIER')")
    public String create(Model model) {
        model.addAttribute("form", new CustomerForm());
        return "customers/form";
    }

    @GetMapping("/{id}/edit")
    @PreAuthorize("hasAnyRole('ADMIN','PHARMACIST','CASHIER')")
    public String edit(@PathVariable Long id, Model model) {
        model.addAttribute("form", service.toForm(id));
        return "customers/form";
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','PHARMACIST','CASHIER')")
    public String save(@Valid @ModelAttribute("form") CustomerForm form, BindingResult result, RedirectAttributes ra) {
        if (result.hasErrors()) { return "customers/form"; }
        service.save(form);
        ra.addFlashAttribute("successMessage", "Customer saved.");
        return "redirect:/customers";
    }

    @PostMapping("/{id}/delete")
    @PreAuthorize("hasAnyRole('ADMIN','PHARMACIST','CASHIER')")
    public String delete(@PathVariable Long id, RedirectAttributes ra) {
        try {
            service.delete(id);
            ra.addFlashAttribute("successMessage", "Customer deleted.");
        } catch (BusinessRuleException ex) {
            ra.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/customers";
    }
}
