package com.pharmasmart.controller;

import com.pharmasmart.dto.ActiveIngredientForm;
import com.pharmasmart.exception.BusinessRuleException;
import com.pharmasmart.service.ActiveIngredientService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/ingredients")
public class ActiveIngredientController {
    private final ActiveIngredientService service;

    public ActiveIngredientController(ActiveIngredientService service) { this.service = service; }

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("page", service.search(q, page));
        model.addAttribute("q", q);
        return "ingredients/list";
    }

    @GetMapping("/new")
    @PreAuthorize("hasAnyRole('ADMIN','INVENTORY_MANAGER')")
    public String create(Model model) {
        model.addAttribute("form", new ActiveIngredientForm());
        return "ingredients/form";
    }

    @GetMapping("/{id}/edit")
    @PreAuthorize("hasAnyRole('ADMIN','INVENTORY_MANAGER')")
    public String edit(@PathVariable Long id, Model model) {
        model.addAttribute("form", service.toForm(id));
        return "ingredients/form";
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('ADMIN','INVENTORY_MANAGER')")
    public String save(@Valid @ModelAttribute("form") ActiveIngredientForm form, BindingResult result, RedirectAttributes ra) {
        if (result.hasErrors()) { return "ingredients/form"; }
        service.save(form);
        ra.addFlashAttribute("successMessage", "Ingredient saved.");
        return "redirect:/ingredients";
    }

    @PostMapping("/{id}/delete")
    @PreAuthorize("hasAnyRole('ADMIN','INVENTORY_MANAGER')")
    public String delete(@PathVariable Long id, RedirectAttributes ra) {
        try {
            service.delete(id);
            ra.addFlashAttribute("successMessage", "Ingredient deleted.");
        } catch (BusinessRuleException ex) {
            ra.addFlashAttribute("errorMessage", ex.getMessage());
        }
        return "redirect:/ingredients";
    }
}
