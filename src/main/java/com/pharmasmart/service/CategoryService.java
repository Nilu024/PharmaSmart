package com.pharmasmart.service;

import java.util.LinkedHashMap;
import java.util.Map;

import com.pharmasmart.constants.Statuses;
import com.pharmasmart.dto.CategoryForm;
import com.pharmasmart.entity.Category;
import com.pharmasmart.exception.BusinessRuleException;
import com.pharmasmart.exception.ResourceNotFoundException;
import com.pharmasmart.repository.CategoryRepository;
import com.pharmasmart.util.Strings;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CategoryService {
	private final CategoryRepository repo;
	private final AuditService audit;

	public CategoryService(CategoryRepository repo, AuditService audit) {
		this.repo = repo;
		this.audit = audit;
	}

	@Transactional(readOnly = true)
	public Page<Category> search(String q, int page) {
		return repo.search(q == null ? "" : q.trim(), PageRequest.of(Math.max(page, 0), 15, Sort.by("categoryName")));
	}

	@Transactional(readOnly = true)
	public Category get(Long id) {
		return repo.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Category %d not found".formatted(id)));
	}

	@Transactional(readOnly = true)
	public CategoryForm toForm(Long id) {
		Category x = get(id);
		CategoryForm f = new CategoryForm();
		f.setId(x.getId());
		f.setCategoryName(x.getCategoryName());
		f.setDescription(x.getDescription());
		return f;
	}

	@Transactional
	public Category save(CategoryForm f) {
		boolean create = f.getId() == null;
		Category x = create ? new Category() : get(f.getId());
		Map<String, Object> before = create ? null : snapshot(x);
		x.setCategoryName(f.getCategoryName().trim());
		x.setDescription(Strings.blankToNull(f.getDescription()));
		if (create) {
			x.setStatus(Statuses.ACTIVE);
		}
		x = repo.save(x);
		audit.log(create ? "CATEGORY_CREATED" : "CATEGORY_UPDATED", "Category", x.getId(), before, snapshot(x));
		return x;
	}

	@Transactional
	public void toggleStatus(Long id) {
		Category x = get(id);
		String old = x.getStatus();
		x.setStatus(Statuses.ACTIVE.equals(old) ? Statuses.INACTIVE : Statuses.ACTIVE);
		audit.log("CATEGORY_STATUS_CHANGED", "Category", x.getId(), Map.of("status", old),
				Map.of("status", x.getStatus()));
	}

	private static Map<String, Object> snapshot(Category x) {
		Map<String, Object> m = new LinkedHashMap<>();
		m.put("categoryName", x.getCategoryName());
		m.put("description", x.getDescription());
		return m;
	}
}
