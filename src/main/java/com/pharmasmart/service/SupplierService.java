package com.pharmasmart.service;

import java.util.LinkedHashMap;
import java.util.Map;

import com.pharmasmart.constants.Statuses;
import com.pharmasmart.dto.SupplierForm;
import com.pharmasmart.entity.Supplier;
import com.pharmasmart.exception.BusinessRuleException;
import com.pharmasmart.exception.ResourceNotFoundException;
import com.pharmasmart.repository.SupplierRepository;
import com.pharmasmart.util.Strings;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SupplierService {
    private final SupplierRepository repo;
    private final AuditService audit;

    public SupplierService(SupplierRepository repo, AuditService audit) { this.repo = repo; this.audit = audit; }

    @Transactional(readOnly = true)
    public Page<Supplier> search(String q, int page) {
        return repo.search(q == null ? "" : q.trim(), PageRequest.of(Math.max(page, 0), 15, Sort.by("supplierName")));
    }

    @Transactional(readOnly = true)
    public Supplier get(Long id) {
        return repo.findById(id).orElseThrow(() -> new ResourceNotFoundException("Supplier %d not found".formatted(id)));
    }

    @Transactional(readOnly = true)
    public SupplierForm toForm(Long id) {
        Supplier x = get(id);
        SupplierForm f = new SupplierForm();
        f.setId(x.getId());
        f.setSupplierName(x.getSupplierName());
        f.setContactPerson(x.getContactPerson());
        f.setPhone(x.getPhone());
        f.setEmail(x.getEmail());
        f.setGstNumber(x.getGstNumber());
        f.setAddress(x.getAddress());
        return f;
    }

    @Transactional
    public Supplier save(SupplierForm f) {
        boolean create = f.getId() == null;
        Supplier x = create ? new Supplier() : get(f.getId());
        Map<String, Object> before = create ? null : snapshot(x);
        x.setSupplierName(f.getSupplierName().trim());
        x.setContactPerson(Strings.blankToNull(f.getContactPerson()));
        x.setPhone(Strings.blankToNull(f.getPhone()));
        x.setEmail(Strings.blankToNull(f.getEmail()));
        x.setGstNumber(Strings.blankToNull(f.getGstNumber()));
        x.setAddress(Strings.blankToNull(f.getAddress()));
        if (create) { x.setStatus(Statuses.ACTIVE); }
        x = repo.save(x);
        audit.log(create ? "SUPPLIER_CREATED" : "SUPPLIER_UPDATED", "Supplier", x.getId(), before, snapshot(x));
        return x;
    }

    @Transactional
    public void toggleStatus(Long id) {
        Supplier x = get(id);
        String old = x.getStatus();
        x.setStatus(Statuses.ACTIVE.equals(old) ? Statuses.INACTIVE : Statuses.ACTIVE);
        audit.log("SUPPLIER_STATUS_CHANGED", "Supplier", x.getId(), Map.of("status", old), Map.of("status", x.getStatus()));
    }

    private static Map<String, Object> snapshot(Supplier x) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("supplierName", x.getSupplierName());
        m.put("contactPerson", x.getContactPerson());
        m.put("phone", x.getPhone());
        m.put("email", x.getEmail());
        m.put("gstNumber", x.getGstNumber());
        m.put("address", x.getAddress());
        return m;
    }
}
