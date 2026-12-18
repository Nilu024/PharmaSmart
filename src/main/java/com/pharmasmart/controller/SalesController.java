package com.pharmasmart.controller;

import com.pharmasmart.constants.Roles;
import com.pharmasmart.dto.Option;
import com.pharmasmart.repository.CustomerRepository;
import com.pharmasmart.repository.PrescriptionRepository;
import com.pharmasmart.security.CurrentUser;
import com.pharmasmart.service.InvoicePdfService;
import com.pharmasmart.service.SalesQueryService;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
@RequestMapping("/sales")
public class SalesController {
    private final SalesQueryService query;
    private final InvoicePdfService pdf;
    private final CustomerRepository customers;
    private final PrescriptionRepository prescriptions;

    public SalesController(SalesQueryService query, InvoicePdfService pdf, CustomerRepository customers, PrescriptionRepository prescriptions) {
        this.query = query; this.pdf = pdf; this.customers = customers; this.prescriptions = prescriptions;
    }

    @GetMapping("/new")
    @Transactional(readOnly = true)
    public String pos(Model model) {
        model.addAttribute("customerOptions", customers.findAll(PageRequest.of(0, 500, Sort.by("customerName"))).stream()
                .map(c -> new Option(c.getId(), c.getCustomerName() + (c.getPhone() == null ? "" : " (" + c.getPhone() + ")"))).toList());
        model.addAttribute("prescriptionOptions", prescriptions.findVerified().stream()
                .map(p -> new Option(p.getId(), p.getPrescriptionNumber() + " - Dr. " + p.getDoctorName()
                        + (p.getCustomer() == null ? "" : " - " + p.getCustomer().getCustomerName()))).toList());
        model.addAttribute("pharmacist", CurrentUser.hasAny(Roles.PHARMACIST, Roles.ADMIN));
        return "sales/pos";
    }

    @GetMapping
    public String list(@RequestParam(defaultValue = "") String q, @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("page", query.search(q, page));
        model.addAttribute("q", q);
        return "sales/list";
    }

    @GetMapping("/{id}")
    public String detail(@PathVariable Long id, Model model) {
        model.addAttribute("d", query.detail(id));
        return "sales/detail";
    }

    @GetMapping("/{id}/invoice.pdf")
    public ResponseEntity<byte[]> invoice(@PathVariable Long id, @RequestParam(defaultValue = "false") boolean download) {
        byte[] bytes = pdf.generate(id);
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .header(HttpHeaders.CONTENT_DISPOSITION, (download ? ContentDisposition.attachment() : ContentDisposition.inline())
                        .filename("invoice-" + id + ".pdf").build().toString())
                .body(bytes);
    }
}
