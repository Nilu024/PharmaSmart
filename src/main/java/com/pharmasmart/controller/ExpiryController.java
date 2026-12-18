package com.pharmasmart.controller;

import java.math.BigDecimal;

import com.pharmasmart.dto.Option;
import com.pharmasmart.exception.BusinessRuleException;
import com.pharmasmart.repository.SupplierRepository;
import com.pharmasmart.service.ExpiryService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/expiry")
public class ExpiryController {
    private static final String WRITE = "hasAnyRole('ADMIN','INVENTORY_MANAGER')";
    private final ExpiryService service;
    private final SupplierRepository suppliers;

    public ExpiryController(ExpiryService service, SupplierRepository suppliers) { this.service = service; this.suppliers = suppliers; }

    @GetMapping
    public String overview(@RequestParam(defaultValue = "90") int window, Model model) {
        model.addAttribute("window", window);
        model.addAttribute("rows", service.overview(window));
        model.addAttribute("open", service.live());
        return "expiry/index";
    }

    @PostMapping("/batches/{batchId}/open")
    @PreAuthorize(WRITE)
    public String open(@PathVariable Long batchId, RedirectAttributes ra) {
        return "redirect:/expiry/actions/" + service.open(batchId).getId();
    }

    @GetMapping("/actions/{id}")
    public String action(@PathVariable Long id, Model model) {
        model.addAttribute("a", service.get(id));
        model.addAttribute("history", service.history(id));
        model.addAttribute("supplierOptions", suppliers.findAll().stream().map(s -> new Option(s.getId(), s.getSupplierName())).toList());
        return "expiry/action";
    }

    @PostMapping("/actions/{id}/decide")
    @PreAuthorize(WRITE)
    public String decide(@PathVariable Long id, @RequestParam String type, @RequestParam(required = false) String remarks,
                         @RequestParam(required = false) BigDecimal discountPercent, @RequestParam(required = false) Long supplierId, RedirectAttributes ra) {
        return run(id, ra, () -> service.decide(id, type, remarks, discountPercent, supplierId), "Decision recorded.");
    }

    @PostMapping("/actions/{id}/execute")
    @PreAuthorize(WRITE)
    public String execute(@PathVariable Long id, @RequestParam(required = false) Long supplierId, RedirectAttributes ra) {
        return run(id, ra, () -> service.execute(id, supplierId), "Action completed and stock updated.");
    }

    @PostMapping("/actions/{id}/cancel")
    @PreAuthorize(WRITE)
    public String cancel(@PathVariable Long id, @RequestParam(required = false) String reason, RedirectAttributes ra) {
        return run(id, ra, () -> service.cancel(id, reason), "Action cancelled.");
    }

    private String run(Long id, RedirectAttributes ra, Runnable r, String ok) {
        try { r.run(); ra.addFlashAttribute("successMessage", ok); } catch (BusinessRuleException ex) { ra.addFlashAttribute("errorMessage", ex.getMessage()); }
        return "redirect:/expiry/actions/" + id;
    }
}
