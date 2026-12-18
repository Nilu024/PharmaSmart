package com.pharmasmart.service;

import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Read access to system_settings. Phase 7 adds the settings entity and edit screen;
 * until then settings are read directly so the layout can show the pharmacy name.
 */
@Service
public class SystemSettingsService {

    private static final Logger log = LoggerFactory.getLogger(SystemSettingsService.class);

    private final JdbcTemplate jdbc;

    public SystemSettingsService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    /** Returns the stored value, or the default when the row is missing, blank, or the database is unreachable. */
    @Transactional(readOnly = true)
    public String get(String key, String defaultValue) {
        try {
            List<String> values = jdbc.queryForList(
                    "SELECT setting_value FROM system_settings WHERE setting_key = ?", String.class, key);
            if (values.isEmpty() || values.get(0) == null || values.get(0).isBlank()) {
                return defaultValue;
            }
            return values.get(0);
        } catch (DataAccessException ex) {
            log.warn("Could not read setting '{}', using default: {}", key, ex.getMessage());
            return defaultValue;
        }
    }
}
