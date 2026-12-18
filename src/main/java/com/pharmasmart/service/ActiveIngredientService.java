package com.pharmasmart.service;

import java.util.LinkedHashMap;
import java.util.Map;

import com.pharmasmart.constants.Statuses;
import com.pharmasmart.dto.ActiveIngredientForm;
import com.pharmasmart.entity.ActiveIngredient;
import com.pharmasmart.exception.BusinessRuleException;
import com.pharmasmart.exception.ResourceNotFoundException;
import com.pharmasmart.repository.ActiveIngredientRepository;
import com.pharmasmart.util.Strings;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ActiveIngredientService {
	private final ActiveIngredientRepository repo;
	private final AuditService audit;

	public ActiveIngredientService(ActiveIngredientRepository repo, AuditService audit) {
		this.repo = repo;
		this.audit = audit;
	}

	@Transactional(readOnly = true)
	public Page<ActiveIngredient> search(String q, int page) {
		return repo.search(q == null ? "" : q.trim(), PageRequest.of(Math.max(page, 0), 15, Sort.by("ingredientName")));
	}

	@Transactional(readOnly = true)
	public ActiveIngredient get(Long id) {
		return repo.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("ActiveIngredient %d not found".formatted(id)));
	}

	@Transactional(readOnly = true)
	public ActiveIngredientForm toForm(Long id) {
		ActiveIngredient x = get(id);
		ActiveIngredientForm f = new ActiveIngredientForm();
		f.setId(x.getId());
		f.setIngredientName(x.getIngredientName());
		f.setStandardName(x.getStandardName());
		f.setDescription(x.getDescription());
		return f;
	}

	@Transactional
	public ActiveIngredient save(ActiveIngredientForm f) {
		boolean create = f.getId() == null;
		ActiveIngredient x = create ? new ActiveIngredient() : get(f.getId());
		Map<String, Object> before = create ? null : snapshot(x);
		x.setIngredientName(f.getIngredientName().trim());
		x.setStandardName(Strings.blankToNull(f.getStandardName()));
		x.setDescription(Strings.blankToNull(f.getDescription()));

		x = repo.save(x);
		audit.log(create ? "ACTIVEINGREDIENT_CREATED" : "ACTIVEINGREDIENT_UPDATED", "ActiveIngredient", x.getId(),
				before, snapshot(x));
		return x;
	}

	@Transactional
	public void delete(Long id) {
		ActiveIngredient x = get(id);
		Map<String, Object> before = snapshot(x);
		try {
			repo.delete(x);
			repo.flush();
		} catch (DataIntegrityViolationException ex) {
			throw new BusinessRuleException("This ingredient is referenced by other records and cannot be deleted.");
		}
		audit.log("ACTIVEINGREDIENT_DELETED", "ActiveIngredient", id, before, null);
	}

	private static Map<String, Object> snapshot(ActiveIngredient x) {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("ingredientName", x.getIngredientName());
		m.put("standardName", x.getStandardName());
		m.put("description", x.getDescription());
		return m;
	}
}
