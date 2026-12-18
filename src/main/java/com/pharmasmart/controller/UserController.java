package com.pharmasmart.controller;

import com.pharmasmart.dto.ProfileForm;
import com.pharmasmart.dto.UserForm;
import com.pharmasmart.exception.BusinessRuleException;
import com.pharmasmart.service.UserService;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** /users/** is ADMIN-only (SecurityConfig). /profile is available to every signed-in user. */
@Controller
public class UserController {
    private final UserService service;

    public UserController(UserService service) { this.service = service; }

    @GetMapping("/users")
    public String list(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("page", service.search(q, page));
        model.addAttribute("q", q);
        return "users/list";
    }

    @GetMapping("/users/new")
    public String create(Model model) { model.addAttribute("form", new UserForm()); return formView(model); }

    @GetMapping("/users/{id}/edit")
    public String edit(@PathVariable Long id, Model model) { model.addAttribute("form", service.toForm(id)); return formView(model); }

    @PostMapping("/users")
    public String save(@Valid @ModelAttribute("form") UserForm form, BindingResult result, Model model, RedirectAttributes ra) {
        if (!result.hasErrors()) {
            try {
                service.save(form);
                ra.addFlashAttribute("successMessage", "User saved.");
                return "redirect:/users";
            } catch (BusinessRuleException ex) { result.reject("business", ex.getMessage()); }
        }
        return formView(model);
    }

    @PostMapping("/users/{id}/toggle")
    public String toggle(@PathVariable Long id, RedirectAttributes ra) {
        try { service.toggleActive(id); ra.addFlashAttribute("successMessage", "User status updated."); }
        catch (BusinessRuleException ex) { ra.addFlashAttribute("errorMessage", ex.getMessage()); }
        return "redirect:/users";
    }

    @GetMapping("/profile")
    public String profile(Model model) { model.addAttribute("form", service.profile()); return "users/profile"; }

    @PostMapping("/profile")
    public String updateProfile(@Valid @ModelAttribute("form") ProfileForm form, BindingResult result, RedirectAttributes ra) {
        if (!result.hasErrors()) {
            try {
                service.updateProfile(form);
                ra.addFlashAttribute("successMessage", "Profile updated.");
                return "redirect:/profile";
            } catch (BusinessRuleException ex) { result.reject("business", ex.getMessage()); }
        }
        return "users/profile";
    }

    private String formView(Model model) { model.addAttribute("allRoles", service.allRoles()); return "users/form"; }
}
