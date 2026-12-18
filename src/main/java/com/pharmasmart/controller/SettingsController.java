package com.pharmasmart.controller;

import java.util.Map;

import com.pharmasmart.entity.SystemSetting;
import com.pharmasmart.repository.SystemSettingRepository;
import com.pharmasmart.security.CurrentUser;
import com.pharmasmart.repository.UserRepository;
import com.pharmasmart.service.AuditService;
import org.springframework.stereotype.Controller;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Application settings. /settings/** is ADMIN-only (SecurityConfig); each change is audited. */
@Controller
@RequestMapping("/settings")
public class SettingsController {
    private final SystemSettingRepository settings;
    private final UserRepository users;
    private final AuditService audit;

    public SettingsController(SystemSettingRepository settings, UserRepository users, AuditService audit) { this.settings = settings; this.users = users; this.audit = audit; }

    @GetMapping
    @Transactional(readOnly = true)
    public String list(Model model) { model.addAttribute("settings", settings.findAllByOrderBySettingKey()); return "settings/list"; }

    @PostMapping
    @Transactional
    public String save(@RequestParam Map<String, String> params, RedirectAttributes ra) {
        int changed = 0;
        for (SystemSetting s : settings.findAllByOrderBySettingKey()) {
            String v = params.get("v_" + s.getId());
            if (v == null) { continue; }
            String old = s.getSettingValue() == null ? "" : s.getSettingValue();
            if (!old.equals(v.trim())) {
                s.setSettingValue(v.trim());
                s.setUpdatedBy(users.getReferenceById(CurrentUser.id()));
                audit.log("SETTING_CHANGED", "SystemSetting", s.getId(), Map.of(s.getSettingKey(), old), Map.of(s.getSettingKey(), v.trim()));
                changed++;
            }
        }
        ra.addFlashAttribute("successMessage", changed == 0 ? "Nothing changed." : changed + " setting(s) saved.");
        return "redirect:/settings";
    }
}
