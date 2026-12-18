package com.pharmasmart.controller;

import com.pharmasmart.repository.AuditLogRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** Read-only view of the append-only audit log. /audit/** is ADMIN-only (SecurityConfig). */
@Controller
public class AuditController {
    private final AuditLogRepository audits;

    public AuditController(AuditLogRepository audits) { this.audits = audits; }

    @GetMapping("/audit")
    @Transactional(readOnly = true)
    public String list(@RequestParam(defaultValue = "") String action, @RequestParam(defaultValue = "") String entity,
                       @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("page", audits.search(action.trim(), entity.trim(), PageRequest.of(Math.max(page, 0), 25)));
        model.addAttribute("action", action); model.addAttribute("entity", entity);
        return "audit/list";
    }
}
