package com.pharmasmart.service;

import java.util.List;

import com.pharmasmart.constants.Roles;
import com.pharmasmart.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Sends digests to active administrators when pharmasmart.mail.enabled=true.
 * Failures are logged, never thrown.
 */
@Service
public class EmailService {
	private static final Logger log = LoggerFactory.getLogger(EmailService.class);
	private final ObjectProvider<JavaMailSender> sender;
	private final UserRepository users;
	private final boolean enabled;
	private final String from;

	public EmailService(ObjectProvider<JavaMailSender> sender, UserRepository users,
			@Value("${pharmasmart.mail.enabled:false}") boolean enabled,
			@Value("${pharmasmart.mail.from:noreply@pharmasmart.local}") String from) {
		this.sender = sender;
		this.users = users;
		this.enabled = enabled;
		this.from = from;
	}

	@Transactional(readOnly = true)
	public void sendToAdmins(String subject, String body) {
		JavaMailSender s = sender.getIfAvailable();
		if (!enabled || s == null) {
			return;
		}
		List<String> to = users.findAll().stream()
				.filter(u -> u.isActive() && u.getRoles().stream().anyMatch(r -> Roles.ADMIN.equals(r.getRoleName())))
				.map(u -> u.getEmail()).toList();
		if (to.isEmpty()) {
			return;
		}
		try {
			SimpleMailMessage m = new SimpleMailMessage();
			m.setFrom(from);
			m.setTo(to.toArray(new String[0]));
			m.setSubject(subject);
			m.setText(body);
			s.send(m);
		} catch (RuntimeException e) {
			log.warn("Could not send e-mail '{}': {}", subject, e.getMessage());
		}
	}
}
