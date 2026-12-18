package com.pharmasmart.service;

import java.util.LinkedHashMap;
import java.util.Map;

import com.pharmasmart.constants.Statuses;
import com.pharmasmart.dto.ManufacturerForm;
import com.pharmasmart.entity.Manufacturer;
import com.pharmasmart.exception.BusinessRuleException;
import com.pharmasmart.exception.ResourceNotFoundException;
import com.pharmasmart.repository.ManufacturerRepository;
import com.pharmasmart.util.Strings;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ManufacturerService {
    private final ManufacturerRepository repo;
    private final AuditService audit;

    public ManufacturerService(ManufacturerRepository repo, AuditService audit) { this.repo = repo; this.audit = audit; }

    @Transactional(readOnly = true)
    public Page<Manufacturer> search(String q, int page) {
        return repo.search(q == null ? "" : q.trim(), PageRequest.of(Math.max(page, 0), 15, Sort.by("manufacturerName")));
    }

    @Transactional(readOnly = true)
    public Manufacturer get(Long id) {
        return repo.findById(id).orElseThrow(() -> new ResourceNotFoundException("Manufacturer %d not found".formatted(id)));
    }

    @Transactional(readOnly = true)
    public ManufacturerForm toForm(Long id) {
        Manufacturer x = get(id);
        ManufacturerForm f = new ManufacturerForm();
        f.setId(x.getId());
        f.setManufacturerName(x.getManufacturerName());
        f.setContactNumber(x.getContactNumber());
        f.setEmail(x.getEmail());
        f.setAddress(x.getAddress());
        return f;
    }

    @Transactional
    public Manufacturer save(ManufacturerForm f) {
        boolean create = f.getId() == null;
        Manufacturer x = create ? new Manufacturer() : get(f.getId());
        Map<String, Object> before = create ? null : snapshot(x);
        x.setManufacturerName(f.getManufacturerName().trim());
        x.setContactNumber(Strings.blankToNull(f.getContactNumber()));
        x.setEmail(Strings.blankToNull(f.getEmail()));
        x.setAddress(Strings.blankToNull(f.getAddress()));

        x = repo.save(x);
        audit.log(create ? "MANUFACTURER_CREATED" : "MANUFACTURER_UPDATED", "Manufacturer", x.getId(), before, snapshot(x));
        return x;
    }

    @Transactional
    public void delete(Long id) {
        Manufacturer x = get(id);
        Map<String, Object> before = snapshot(x);
        try {
            repo.delete(x);
            repo.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new BusinessRuleException("This manufacturer is referenced by other records and cannot be deleted.");
        }
        audit.log("MANUFACTURER_DELETED", "Manufacturer", id, before, null);
    }

    private static Map<String, Object> snapshot(Manufacturer x) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("manufacturerName", x.getManufacturerName());
        m.put("contactNumber", x.getContactNumber());
        m.put("email", x.getEmail());
        m.put("address", x.getAddress());
        return m;
    }
}
