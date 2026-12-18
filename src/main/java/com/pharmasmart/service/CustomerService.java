package com.pharmasmart.service;

import java.util.LinkedHashMap;
import java.util.Map;

import com.pharmasmart.constants.Statuses;
import com.pharmasmart.dto.CustomerForm;
import com.pharmasmart.entity.Customer;
import com.pharmasmart.exception.BusinessRuleException;
import com.pharmasmart.exception.ResourceNotFoundException;
import com.pharmasmart.repository.CustomerRepository;
import com.pharmasmart.util.Strings;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerService {
	private final CustomerRepository repo;
	private final AuditService audit;

	public CustomerService(CustomerRepository repo, AuditService audit) {
		this.repo = repo;
		this.audit = audit;
	}

	@Transactional(readOnly = true)
	public Page<Customer> search(String q, int page) {
		return repo.search(q == null ? "" : q.trim(), PageRequest.of(Math.max(page, 0), 15, Sort.by("customerName")));
	}

	@Transactional(readOnly = true)
	public Customer get(Long id) {
		return repo.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Customer %d not found".formatted(id)));
	}

	@Transactional(readOnly = true)
	public CustomerForm toForm(Long id) {
		Customer x = get(id);
		CustomerForm f = new CustomerForm();
		f.setId(x.getId());
		f.setCustomerName(x.getCustomerName());
		f.setPhone(x.getPhone());
		f.setEmail(x.getEmail());
		f.setStateCode(x.getStateCode());
		f.setGstin(x.getGstin());
		f.setAddress(x.getAddress());
		return f;
	}

	@Transactional
	public Customer save(CustomerForm f) {
		boolean create = f.getId() == null;
		Customer x = create ? new Customer() : get(f.getId());
		Map<String, Object> before = create ? null : snapshot(x);
		x.setCustomerName(f.getCustomerName().trim());
		x.setPhone(Strings.blankToNull(f.getPhone()));
		x.setEmail(Strings.blankToNull(f.getEmail()));
		x.setStateCode(Strings.blankToNull(f.getStateCode()));
		x.setGstin(Strings.blankToNull(f.getGstin()));
		x.setAddress(Strings.blankToNull(f.getAddress()));

		x = repo.save(x);
		audit.log(create ? "CUSTOMER_CREATED" : "CUSTOMER_UPDATED", "Customer", x.getId(), before, snapshot(x));
		return x;
	}

	@Transactional
	public void delete(Long id) {
		Customer x = get(id);
		Map<String, Object> before = snapshot(x);
		try {
			repo.delete(x);
			repo.flush();
		} catch (DataIntegrityViolationException ex) {
			throw new BusinessRuleException("This customer is referenced by other records and cannot be deleted.");
		}
		audit.log("CUSTOMER_DELETED", "Customer", id, before, null);
	}

	private static Map<String, Object> snapshot(Customer x) {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("customerName", x.getCustomerName());
		m.put("phone", x.getPhone());
		m.put("email", x.getEmail());
		m.put("stateCode", x.getStateCode());
		m.put("gstin", x.getGstin());
		m.put("address", x.getAddress());
		return m;
	}
}
