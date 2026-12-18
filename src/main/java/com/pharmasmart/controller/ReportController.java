package com.pharmasmart.controller;

import java.time.LocalDate;

import com.pharmasmart.dto.ReportData;
import com.pharmasmart.service.ReportExporter;
import com.pharmasmart.service.ReportService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

@Controller
public class ReportController {
    private final ReportService reports;
    private final ReportExporter exporter;

    public ReportController(ReportService reports, ReportExporter exporter) { this.reports = reports; this.exporter = exporter; }

    @GetMapping("/reports")
    public String index(Model model) { model.addAttribute("types", ReportService.TYPES); return "reports/index"; }

    /** Sales and profit reports are owner-only; stock and expiry reports are also open to the inventory manager. */
    @GetMapping("/reports/{type}/view")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('INVENTORY_MANAGER') and !{'sales','profit'}.contains(#type))")
    public String view(@PathVariable String type, @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                       @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to, Model model) {
        LocalDate end = to == null ? LocalDate.now() : to;
        LocalDate start = from == null ? end.withDayOfMonth(1) : from;
        model.addAttribute("report", reports.build(type, start, end));
        model.addAttribute("type", type); model.addAttribute("from", start); model.addAttribute("to", end);
        model.addAttribute("exportBase", "/reports/" + type);
        return "reports/view";
    }

    @GetMapping("/reports/{type}/export.{ext}")
    @PreAuthorize("hasRole('ADMIN') or (hasRole('INVENTORY_MANAGER') and !{'sales','profit'}.contains(#type))")
    public ResponseEntity<byte[]> export(@PathVariable String type, @PathVariable String ext,
                                         @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from, @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return file(reports.build(type, from, to), ext, type);
    }

    @GetMapping("/compliance")
    public String register(@RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                           @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to, Model model) {
        LocalDate end = to == null ? LocalDate.now() : to;
        LocalDate start = from == null ? end.minusDays(30) : from;
        model.addAttribute("report", reports.restrictedRegister(start, end));
        model.addAttribute("from", start); model.addAttribute("to", end);
        return "compliance/register";
    }

    @GetMapping("/compliance/export.{ext}")
    public ResponseEntity<byte[]> exportRegister(@PathVariable String ext, @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
                                                 @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return file(reports.restrictedRegister(from, to), ext, "restricted-drug-register");
    }

    private ResponseEntity<byte[]> file(ReportData data, String ext, String name) {
        boolean pdf = "pdf".equals(ext);
        byte[] body = pdf ? exporter.toPdf(data) : exporter.toExcel(data);
        MediaType type = pdf ? MediaType.APPLICATION_PDF : MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        return ResponseEntity.ok().contentType(type)
                .header(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment().filename(name + (pdf ? ".pdf" : ".xlsx")).build().toString()).body(body);
    }
}
