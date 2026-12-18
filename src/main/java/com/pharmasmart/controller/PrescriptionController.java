package com.pharmasmart.controller;

import java.util.Map;

import com.pharmasmart.dto.Option;
import com.pharmasmart.dto.PrescriptionForm;
import com.pharmasmart.exception.BusinessRuleException;
import com.pharmasmart.repository.CustomerRepository;
import com.pharmasmart.repository.MedicineRepository;
import com.pharmasmart.service.PrescriptionService;
import jakarta.validation.Valid;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** /prescriptions/** is limited to ADMIN and PHARMACIST in SecurityConfig. */
@Controller
@RequestMapping("/prescriptions")
public class PrescriptionController {
    private final PrescriptionService service;
    private final CustomerRepository customers;
    private final MedicineRepository medicines;

    public PrescriptionController(PrescriptionService service, CustomerRepository customers, MedicineRepository medicines) {
        this.service = service; this.customers = customers; this.medicines = medicines;
    }

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("page", service.search(q, page)); model.addAttribute("q", q);
        return "prescriptions/list";
    }

    @GetMapping("/new")
    public String create(Model model) {
        PrescriptionForm f = new PrescriptionForm();
        f.getItems().add(new PrescriptionForm.Item());
        model.addAttribute("form", f);
        return formView(model);
    }

    @PostMapping
    public String save(@Valid @ModelAttribute("form") PrescriptionForm form, BindingResult result, @RequestParam(value = "document", required = false) MultipartFile document,
                       Model model, RedirectAttributes ra) {
        if (!result.hasErrors()) {
            try {
                Long id = service.create(form, document).getId();
                ra.addFlashAttribute("successMessage", "Prescription saved. It must be verified before restricted drugs can be billed.");
                return "redirect:/prescriptions/" + id;
            } catch (BusinessRuleException ex) { result.reject("business", ex.getMessage()); }
        }
        return formView(model);
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model) { model.addAttribute("d", service.detail(id)); return "prescriptions/detail"; }

    @PostMapping("/{id}/verify")
    public String verify(@PathVariable Long id, @RequestParam boolean approve, RedirectAttributes ra) {
        try { service.verify(id, approve); ra.addFlashAttribute("successMessage", approve ? "Prescription verified." : "Prescription rejected."); }
        catch (BusinessRuleException ex) { ra.addFlashAttribute("errorMessage", ex.getMessage()); }
        return "redirect:/prescriptions/" + id;
    }

    @GetMapping("/{id}/document")
    public ResponseEntity<Resource> document(@PathVariable Long id) {
        Map.Entry<String, Resource> doc = service.document(id);
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(doc.getKey()))
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.inline().filename("prescription-" + id).build().toString())
                .header("Cache-Control", "no-store").body(doc.getValue());
    }

    private String formView(Model model) {
        model.addAttribute("customerOptions", customers.findAll(PageRequest.of(0, 500, Sort.by("customerName"))).stream().map(c -> new Option(c.getId(), c.getCustomerName())).toList());
        model.addAttribute("medicineOptions", medicines.findByStatusOrderByMedicineName("ACTIVE").stream()
                .map(m -> new Option(m.getId(), m.getMedicineName() + (m.getStrength() == null ? "" : " " + m.getStrength()) + " [" + m.getPrescriptionCategory() + "]")).toList());
        return "prescriptions/form";
    }
}
