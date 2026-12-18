package com.pharmasmart.controller;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

import com.pharmasmart.dto.Option;
import com.pharmasmart.dto.PurchaseReturnForm;
import com.pharmasmart.dto.SalesReturnForm;
import com.pharmasmart.exception.BusinessRuleException;
import com.pharmasmart.repository.SupplierRepository;
import com.pharmasmart.service.InventoryService;
import com.pharmasmart.service.ReturnsService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/returns")
public class ReturnsController {
    private static final String SALES_STAFF = "hasAnyRole('ADMIN','PHARMACIST','CASHIER')";
    private static final String APPROVER = "hasAnyRole('ADMIN','PHARMACIST')";
    private static final String BUYING = "hasAnyRole('ADMIN','INVENTORY_MANAGER')";
    private final ReturnsService service;
    private final SupplierRepository suppliers;
    private final InventoryService inventory;

    public ReturnsController(ReturnsService service, SupplierRepository suppliers, InventoryService inventory) {
        this.service = service; this.suppliers = suppliers; this.inventory = inventory;
    }

    @GetMapping
    public String list(@RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("sales", service.recentSalesReturns(page));
        model.addAttribute("purchases", service.recentPurchaseReturns(page));
        return "returns/list";
    }

    @GetMapping("/sales/new")
    @PreAuthorize(SALES_STAFF)
    public String newSalesReturn(@RequestParam Long saleId, Model model) {
        SalesReturnForm f = new SalesReturnForm();
        f.setSaleId(saleId);
        service.returnable(saleId).forEach(r -> { SalesReturnForm.Row row = new SalesReturnForm.Row(); row.setSaleItemId(r.item().getId()); f.getRows().add(row); });
        model.addAttribute("form", f);
        model.addAttribute("sale", service.sale(saleId));
        model.addAttribute("lines", service.returnable(saleId));
        return "returns/sales-new";
    }

    @PostMapping("/sales")
    @PreAuthorize(SALES_STAFF)
    public String createSalesReturn(@ModelAttribute("form") SalesReturnForm form, Model model, RedirectAttributes ra) {
        try {
            Long id = service.createSalesReturn(form).getId();
            ra.addFlashAttribute("successMessage", "Return recorded. A pharmacist must approve restocking.");
            return "redirect:/returns/sales/" + id;
        } catch (BusinessRuleException ex) {
            model.addAttribute("error", ex.getMessage());
            model.addAttribute("sale", service.sale(form.getSaleId()));
            model.addAttribute("lines", service.returnable(form.getSaleId()));
            return "returns/sales-new";
        }
    }

    @GetMapping("/sales/{id}")
    public String salesReturn(@PathVariable Long id, Model model) { model.addAttribute("d", service.salesReturn(id)); return "returns/sales-detail"; }

    @PostMapping("/sales/{id}/approve")
    @PreAuthorize(APPROVER)
    public String approve(@PathVariable Long id, @RequestParam Map<String, String> params, RedirectAttributes ra) {
        Map<Long, BigDecimal> restock = new HashMap<>();
        params.forEach((k, v) -> { if (k.startsWith("restock_") && !v.isBlank()) { restock.put(Long.valueOf(k.substring(8)), new BigDecimal(v)); } });
        try { service.approveSalesReturn(id, restock); ra.addFlashAttribute("successMessage", "Return approved and stock updated."); }
        catch (BusinessRuleException ex) { ra.addFlashAttribute("errorMessage", ex.getMessage()); }
        return "redirect:/returns/sales/" + id;
    }

    @PostMapping("/sales/{id}/reject")
    @PreAuthorize(APPROVER)
    public String reject(@PathVariable Long id, @RequestParam(defaultValue = "") String reason, RedirectAttributes ra) {
        try { service.rejectSalesReturn(id, reason); ra.addFlashAttribute("successMessage", "Return rejected."); }
        catch (BusinessRuleException ex) { ra.addFlashAttribute("errorMessage", ex.getMessage()); }
        return "redirect:/returns/sales/" + id;
    }

    @GetMapping("/purchases/new")
    @PreAuthorize(BUYING)
    public String newPurchaseReturn(Model model) {
        PurchaseReturnForm f = new PurchaseReturnForm();
        f.getRows().add(new PurchaseReturnForm.Row());
        model.addAttribute("form", f);
        return purchaseView(model);
    }

    @PostMapping("/purchases")
    @PreAuthorize(BUYING)
    public String createPurchaseReturn(@ModelAttribute("form") PurchaseReturnForm form, Model model, RedirectAttributes ra) {
        try {
            Long id = service.createPurchaseReturn(form).getId();
            ra.addFlashAttribute("successMessage", "Return to supplier recorded and stock deducted.");
            return "redirect:/returns/purchases/" + id;
        } catch (BusinessRuleException ex) {
            model.addAttribute("error", ex.getMessage());
            return purchaseView(model);
        }
    }

    @GetMapping("/purchases/{id}")
    public String purchaseReturn(@PathVariable Long id, Model model) { model.addAttribute("d", service.purchaseReturn(id)); return "returns/purchase-detail"; }

    private String purchaseView(Model model) {
        model.addAttribute("supplierOptions", suppliers.findAll().stream().map(s -> new Option(s.getId(), s.getSupplierName())).toList());
        model.addAttribute("batchOptions", inventory.allInStock().stream()
                .map(b -> new Option(b.getId(), b.getMedicine().getMedicineName() + " - batch " + b.getBatchNumber() + " (" + b.getAvailableQuantity().stripTrailingZeros().toPlainString() + " in stock)")).toList());
        return "returns/purchase-new";
    }
}
