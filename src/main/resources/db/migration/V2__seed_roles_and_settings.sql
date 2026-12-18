-- Reference data required for the application to start.
INSERT INTO roles (role_name, description) VALUES
    ('ADMIN',             'Owner/administrator: users, catalogue, inventory, reports, settings and audit logs'),
    ('PHARMACIST',        'Sales, prescription verification, restricted drugs and FEFO overrides'),
    ('CASHIER',           'Billing, payments, invoices and customer transactions'),
    ('INVENTORY_MANAGER', 'Suppliers, purchases, batches, stock movements and expiry actions');

INSERT INTO system_settings (setting_key, setting_value, description) VALUES
    ('pharmacy.name',          'PharmaSmart Pharmacy', 'Shop name shown in the app and on invoices'),
    ('pharmacy.address',       '',                     'Shop address printed on invoices'),
    ('pharmacy.gstin',         '',                     'Shop GSTIN printed on invoices'),
    ('pharmacy.state_code',    '',                     'Two-digit GST state code of the shop; compared with the customer state to choose CGST+SGST or IGST'),
    ('pharmacy.drug_licence',  '',                     'Drug licence number(s) printed on invoices'),
    ('expiry.alert_days',      '30,60,90',             'Expiry horizons (days) used by the expiry job and dashboard'),
    ('invoice.prefix',         'INV',                  'Prefix for invoice numbers, e.g. INV/2026-27/000123');
