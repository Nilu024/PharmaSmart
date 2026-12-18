package com.pharmasmart.controller;

import java.util.List;

import com.pharmasmart.constants.DrugSchedule;
import com.pharmasmart.dto.MedicineForm;
import com.pharmasmart.dto.Option;
import com.pharmasmart.exception.BusinessRuleException;
import com.pharmasmart.service.MedicineService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/medicines")
public class MedicineController {
    private static final String WRITE = "hasAnyRole('ADMIN','INVENTORY_MANAGER')";
    private final MedicineService service;

    public MedicineController(MedicineService service) { this.service = service; }

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("page", service.search(q, page));
        model.addAttribute("q", q);
        return "medicines/list";
    }

    @GetMapping("/new")
    @PreAuthorize(WRITE)
    public String create(Model model) {
        model.addAttribute("form", MedicineService.blankForm());
        return formView(model);
    }

    @GetMapping("/{id}/edit")
    @PreAuthorize(WRITE)
    public String edit(@PathVariable Long id, Model model) {
        MedicineForm f = service.toForm(id);
        if (f.getIngredients().isEmpty()) { f.getIngredients().add(new MedicineForm.IngredientRow()); }
        model.addAttribute("form", f);
        return formView(model);
    }

    @PostMapping
    @PreAuthorize(WRITE)
    public String save(@Valid @ModelAttribute("form") MedicineForm form, BindingResult result, Model model, RedirectAttributes ra) {
        if (!result.hasErrors()) {
            try {
                service.save(form);
                ra.addFlashAttribute("successMessage", "Medicine saved.");
                return "redirect:/medicines";
            } catch (BusinessRuleException ex) {
                result.reject("business", ex.getMessage());
            }
        }
        return formView(model);
    }

    @PostMapping("/{id}/toggle")
    @PreAuthorize(WRITE)
    public String toggle(@PathVariable Long id, RedirectAttributes ra) {
        service.toggleStatus(id);
        ra.addFlashAttribute("successMessage", "Status updated.");
        return "redirect:/medicines";
    }

    private String formView(Model model) {
        model.addAttribute("categoryOptions", service.activeCategories().stream().map(c -> new Option(c.getId(), c.getCategoryName())).toList());
        model.addAttribute("manufacturerOptions", service.allManufacturers().stream().map(c -> new Option(c.getId(), c.getManufacturerName())).toList());
        model.addAttribute("ingredientOptions", service.allIngredients().stream().map(c -> new Option(c.getId(), c.getIngredientName())).toList());
        model.addAttribute("schedules", List.of(DrugSchedule.values()));
        return "medicines/form";
    }
}
