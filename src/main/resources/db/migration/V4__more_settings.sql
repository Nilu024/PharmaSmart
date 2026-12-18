INSERT INTO system_settings (setting_key, setting_value, description) VALUES
    ('prescription.validity_days', '180', 'Prescriptions older than this many days cannot be used for restricted drugs (confirm the legal period for your state)'),
    ('dead_stock.days',            '90',  'A medicine with stock and no sale for this many days is reported as dead stock'),
    ('reorder.lead_time_days',     '7',   'Default supplier lead time used by reorder suggestions'),
    ('reorder.cover_days',         '14',  'Days of sales a reorder suggestion should cover on top of the lead time');
