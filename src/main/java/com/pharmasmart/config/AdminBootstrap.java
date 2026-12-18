package com.pharmasmart.config;

import java.util.Set;

import com.pharmasmart.constants.Roles;
import com.pharmasmart.constants.Statuses;
import com.pharmasmart.entity.User;
import com.pharmasmart.repository.RoleRepository;
import com.pharmasmart.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the first ADMIN from ADMIN_EMAIL / ADMIN_PASSWORD when the users
 * table is empty.
 */
@Component
public class AdminBootstrap implements ApplicationRunner {
	private static final Logger log = LoggerFactory.getLogger(AdminBootstrap.class);
	private final UserRepository users;
	private final RoleRepository roles;
	private final PasswordEncoder encoder;
	private final String email;
	private final String password;

	public AdminBootstrap(UserRepository users, RoleRepository roles, PasswordEncoder encoder,
			@Value("${pharmasmart.admin.email:}") String email,
			@Value("${pharmasmart.admin.password:}") String password) {
		this.users = users;
		this.roles = roles;
		this.encoder = encoder;
		this.email = email;
		this.password = password;
	}

	@Override
	@Transactional
	public void run(ApplicationArguments args) {
		if (users.count() > 0) {
			return;
		}
		String loginEmail = email.isBlank() ? "admin@pharmasmart.local" : email.trim().toLowerCase();
		String loginPassword = password;
		boolean generated = false;
		if (loginPassword.length() < 10) {
			// No usable ADMIN_PASSWORD: generate one so the system is never left without an
			// administrator.
			byte[] bytes = new byte[12];
			new java.security.SecureRandom().nextBytes(bytes);
			loginPassword = java.util.Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
			generated = true;
		}
		User u = new User();
		u.setFullName("Administrator");
		u.setEmail(loginEmail);
		u.setPassword(encoder.encode(loginPassword));
		u.setStatus(Statuses.ACTIVE);
		u.setRoles(Set.of(roles.findByRoleName(Roles.ADMIN).orElseThrow()));
		users.save(u);
		if (generated) {
			log.warn(
					"\n==============================================================\n FIRST ADMINISTRATOR CREATED (shown once)\n   Email:    {}\n   Password: {}\n Sign in, then change the password under My profile.\n==============================================================",
					u.getEmail(), loginPassword);
		} else {
			log.info("Created first administrator {}", u.getEmail());
		}
	}
}