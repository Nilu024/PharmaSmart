package com.pharmasmart.controller;

import com.pharmasmart.service.AlternativesService;
import com.pharmasmart.repository.MedicineRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class AlternativesController {
    private final AlternativesService service;
    private final MedicineRepository medicines;

    public AlternativesController(AlternativesService service, MedicineRepository medicines) { this.service = service; this.medicines = medicines; }

    @GetMapping("/alternatives")
    @Transactional(readOnly = true)
    public String index(@RequestParam(defaultValue = "") String q, @RequestParam(required = false) Long medicineId, Model model) {
        model.addAttribute("q", q);
        if (medicineId != null) { model.addAttribute("result", service.find(medicineId)); }
        else if (q.trim().length() >= 2) { model.addAttribute("matches", medicines.searchActive(q.trim(), PageRequest.of(0, 20))); }
        return "alternatives/index";
    }
}
