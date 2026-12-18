package com.pharmasmart.controller;

import com.pharmasmart.dto.Option;
import com.pharmasmart.dto.PurchaseOrderForm;
import com.pharmasmart.dto.ReceiptForm;
import com.pharmasmart.exception.BusinessRuleException;
import com.pharmasmart.service.PurchaseService;
import jakarta.validation.Valid;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** /purchases/** is limited to ADMIN and INVENTORY_MANAGER in SecurityConfig. */
@Controller
@RequestMapping("/purchases")
public class PurchaseController {
    private final PurchaseService service;

    public PurchaseController(PurchaseService service) { this.service = service; }

    @GetMapping
    public String list(@RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("page", service.list(page));
        return "purchases/list";
    }

    @GetMapping("/new")
    public String create(Model model) {
        PurchaseOrderForm f = new PurchaseOrderForm();
        f.getItems().add(new PurchaseOrderForm.ItemRow());
        model.addAttribute("form", f);
        return newView(model);
    }

    @PostMapping
    public String save(@Valid @ModelAttribute("form") PurchaseOrderForm form, BindingResult result, Model model, RedirectAttributes ra) {
        if (!result.hasErrors()) {
            try {
                Long id = service.create(form).getId();
                ra.addFlashAttribute("successMessage", "Purchase order created as a draft.");
                return "redirect:/purchases/" + id;
            } catch (BusinessRuleException ex) { result.reject("business", ex.getMessage()); }
        }
        return newView(model);
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model) { model.addAttribute("d", service.detail(id)); return "purchases/detail"; }

    @PostMapping("/{id}/place")
    public String place(@PathVariable Long id, RedirectAttributes ra) { return act(ra, id, () -> service.place(id), "Order placed."); }

    @PostMapping("/{id}/cancel")
    public String cancel(@PathVariable Long id, RedirectAttributes ra) { return act(ra, id, () -> service.cancel(id), "Order cancelled."); }

    @GetMapping("/{id}/receive")
    public String receiveForm(@PathVariable Long id, Model model) {
        model.addAttribute("d", service.detail(id));
        model.addAttribute("form", service.blankReceipt(id));
        return "purchases/receive";
    }

    @PostMapping("/{id}/receive")
    public String receive(@PathVariable Long id, @ModelAttribute("form") ReceiptForm form, Model model, RedirectAttributes ra) {
        try {
            service.receive(id, form);
            ra.addFlashAttribute("successMessage", "Goods received and stock updated.");
            return "redirect:/purchases/" + id;
        } catch (BusinessRuleException ex) {
            model.addAttribute("error", ex.getMessage());
            model.addAttribute("d", service.detail(id));
            return "purchases/receive";
        }
    }

    private String act(RedirectAttributes ra, Long id, Runnable r, String ok) {
        try { r.run(); ra.addFlashAttribute("successMessage", ok); } catch (BusinessRuleException ex) { ra.addFlashAttribute("errorMessage", ex.getMessage()); }
        return "redirect:/purchases/" + id;
    }

    private String newView(Model model) {
        model.addAttribute("supplierOptions", service.activeSuppliers().stream().map(s -> new Option(s.getId(), s.getSupplierName())).toList());
        model.addAttribute("medicineOptions", service.activeMedicines().stream()
                .map(m -> new Option(m.getId(), m.getMedicineName() + (m.getStrength() == null ? "" : " " + m.getStrength()))).toList());
        return "purchases/new";
    }
}
