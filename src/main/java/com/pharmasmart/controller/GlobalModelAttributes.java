package com.pharmasmart.controller;

import java.util.Set;

import com.pharmasmart.constants.SettingKeys;
import com.pharmasmart.repository.NotificationRepository;
import com.pharmasmart.security.AppUserDetails;
import com.pharmasmart.security.CurrentUser;
import com.pharmasmart.service.SystemSettingsService;
import org.springframework.dao.DataAccessException;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Values every page's layout needs: shop name, signed-in user, roles (for the sidebar) and unread count. */
@ControllerAdvice
public class GlobalModelAttributes {
    private final SystemSettingsService settings;
    private final NotificationRepository notifications;

    public GlobalModelAttributes(SystemSettingsService settings, NotificationRepository notifications) {
        this.settings = settings;
        this.notifications = notifications;
    }

    @ModelAttribute("pharmacyName")
    public String pharmacyName() { return settings.get(SettingKeys.PHARMACY_NAME, "PharmaSmart"); }

    @ModelAttribute("currentUserName")
    public String currentUserName() { AppUserDetails d = CurrentUser.get(); return d == null ? null : d.getFullName(); }

    @ModelAttribute("roles")
    public Set<String> roles() { return CurrentUser.roles(); }

    @ModelAttribute("unreadCount")
    public long unreadCount() {
        Long id = CurrentUser.id();
        if (id == null) { return 0; }
        try { return notifications.countUnread(id); } catch (DataAccessException e) { return 0; }
    }
}
