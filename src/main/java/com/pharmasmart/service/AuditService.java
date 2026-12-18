package com.pharmasmart.service;

import java.util.Map;

import com.pharmasmart.entity.AuditLog;
import com.pharmasmart.entity.User;
import com.pharmasmart.repository.AuditLogRepository;
import com.pharmasmart.repository.UserRepository;
import com.pharmasmart.security.CurrentUser;
import com.pharmasmart.util.Json;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/**
 * Append-only audit trail. Joins the caller's transaction, so an audit row
 * exists exactly when the audited change committed. There is intentionally no
 * update or delete method anywhere.
 */
@Service
public class AuditService {

	private final AuditLogRepository audits;
	private final UserRepository users;

	public AuditService(AuditLogRepository audits, UserRepository users) {
		this.audits = audits;
		this.users = users;
	}

	@Transactional
	public void log(String action, String entityName, Long entityId, Map<String, ?> oldValues,
			Map<String, ?> newValues) {
		logAs(CurrentUser.id(), action, entityName, entityId, oldValues, newValues);
	}

	@Transactional
	public void logAs(Long userId, String action, String entityName, Long entityId, Map<String, ?> oldValues,
			Map<String, ?> newValues) {
		AuditLog a = new AuditLog();
		if (userId != null) {
			a.setUser(users.getReferenceById(userId));
		}
		a.setAction(action);
		a.setEntityName(entityName);
		a.setEntityId(entityId);
		a.setOldValues(Json.of(oldValues));
		a.setNewValues(Json.of(newValues));
		a.setIpAddress(clientIp());
		audits.save(a);
	}

	/**
	 * For login events, where the user is identified by e-mail rather than by the
	 * security context.
	 */
	@Transactional
	public void logLogin(String action, String email) {
		User u = email == null ? null : users.findByEmailIgnoreCase(email.trim()).orElse(null);
		logAs(u == null ? null : u.getId(), action, "User", u == null ? null : u.getId(), null,
				Map.of("email", email == null ? "" : email));
	}

	private static String clientIp() {
		if (RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes sra) {
			HttpServletRequest r = sra.getRequest();
			return r.getRemoteAddr();
		}
		return null;
	}
}
