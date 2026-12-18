package com.pharmasmart.controller;

import java.math.BigDecimal;
import java.io.IOException;
import java.util.List;

import com.pharmasmart.constants.BatchStatus;
import com.pharmasmart.dto.BatchForm;
import com.pharmasmart.exception.BusinessRuleException;
import com.pharmasmart.service.InventoryService;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/inventory")
public class InventoryController {
    private static final String WRITE = "hasAnyRole('ADMIN','INVENTORY_MANAGER')";
    private final InventoryService service;

    public InventoryController(InventoryService service) { this.service = service; }

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "") String status,
                       @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("page", service.search(q, status, page));
        model.addAttribute("q", q); model.addAttribute("status", status);
        model.addAttribute("statuses", BatchStatus.values());
        return "inventory/list";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("batch", service.get(id));
        model.addAttribute("movements", service.movements(id, page));
        model.addAttribute("statuses", BatchStatus.values());
        return "inventory/detail";
    }

    @GetMapping("/new")
    @PreAuthorize(WRITE)
    public String create(Model model) { model.addAttribute("form", new BatchForm()); return newView(model); }

    @PostMapping("/new")
    @PreAuthorize(WRITE)
    public String register(@Valid @ModelAttribute("form") BatchForm form, BindingResult result, Model model, RedirectAttributes ra) {
        if (!result.hasErrors()) {
            try {
                Long id = service.registerOpeningBatch(form).getId();
                ra.addFlashAttribute("successMessage", "Batch registered.");
                return "redirect:/inventory/" + id;
            } catch (BusinessRuleException ex) { result.reject("business", ex.getMessage()); }
        }
        return newView(model);
    }

    @PostMapping("/{id}/adjust")
    @PreAuthorize(WRITE)
    public String adjust(@PathVariable Long id, @RequestParam String type, @RequestParam BigDecimal delta, @RequestParam String reason, RedirectAttributes ra) {
        return run(ra, id, () -> service.adjust(id, type, delta, reason), "Stock adjusted.");
    }

    @PostMapping("/{id}/status")
    @PreAuthorize("hasAnyRole('ADMIN','INVENTORY_MANAGER','PHARMACIST')")
    public String status(@PathVariable Long id, @RequestParam BatchStatus status, @RequestParam String reason, RedirectAttributes ra) {
        return run(ra, id, () -> service.changeStatus(id, status, reason), "Batch status updated.");
    }

    @PostMapping("/{id}/prices")
    @PreAuthorize(WRITE)
    public String prices(@PathVariable Long id, @RequestParam String unit, @RequestParam BigDecimal mrp, @RequestParam BigDecimal selling, RedirectAttributes ra) {
        return run(ra, id, () -> service.updatePrices(id, unit, mrp, selling), "Prices updated.");
    }

    @GetMapping("/import")
    @PreAuthorize(WRITE)
    public String importPage() { return "inventory/import"; }

    @PostMapping("/import")
    @PreAuthorize(WRITE)
    public String importCsv(@RequestParam("file") MultipartFile file, Model model, RedirectAttributes ra) throws IOException {
        if (file.isEmpty()) { model.addAttribute("errors", List.of("Choose a CSV file.")); return "inventory/import"; }
        try {
            List<String> errors = service.importOpeningStock(file.getBytes());
            if (!errors.isEmpty()) { model.addAttribute("errors", errors); return "inventory/import"; }
        } catch (BusinessRuleException ex) { model.addAttribute("errors", List.of(ex.getMessage())); return "inventory/import"; }
        ra.addFlashAttribute("successMessage", "Opening stock imported.");
        return "redirect:/inventory";
    }

    private String run(RedirectAttributes ra, Long id, Runnable action, String ok) {
        try { action.run(); ra.addFlashAttribute("successMessage", ok); }
        catch (BusinessRuleException ex) { ra.addFlashAttribute("errorMessage", ex.getMessage()); }
        return "redirect:/inventory/" + id;
    }

    private String newView(Model model) {
        model.addAttribute("medicineOptions", service.activeMedicines().stream()
                .map(m -> new com.pharmasmart.dto.Option(m.getId(), m.getMedicineName() + (m.getStrength() == null ? "" : " " + m.getStrength()))).toList());
        return "inventory/new";
    }
}
