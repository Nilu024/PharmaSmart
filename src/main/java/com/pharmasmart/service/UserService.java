package com.pharmasmart.service;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import com.pharmasmart.constants.Statuses;
import com.pharmasmart.dto.ProfileForm;
import com.pharmasmart.dto.UserForm;
import com.pharmasmart.entity.Role;
import com.pharmasmart.entity.User;
import com.pharmasmart.exception.BusinessRuleException;
import com.pharmasmart.exception.ResourceNotFoundException;
import com.pharmasmart.repository.RoleRepository;
import com.pharmasmart.repository.UserRepository;
import com.pharmasmart.security.CurrentUser;
import com.pharmasmart.util.Strings;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class UserService {
    private static final int MIN_PASSWORD = 10;
    private final UserRepository users;
    private final RoleRepository roles;
    private final PasswordEncoder encoder;
    private final AuditService audit;

    public UserService(UserRepository users, RoleRepository roles, PasswordEncoder encoder, AuditService audit) {
        this.users = users; this.roles = roles; this.encoder = encoder; this.audit = audit;
    }

    @Transactional(readOnly = true)
    public Page<User> search(String q, int page) {
        return users.search(q == null ? "" : q.trim(), PageRequest.of(Math.max(page, 0), 15, Sort.by("fullName")));
    }

    @Transactional(readOnly = true)
    public User get(Long id) { return users.findById(id).orElseThrow(() -> new ResourceNotFoundException("User " + id + " not found")); }

    @Transactional(readOnly = true)
    public List<Role> allRoles() { return roles.findAll(Sort.by("roleName")); }

    @Transactional(readOnly = true)
    public UserForm toForm(Long id) {
        User u = get(id);
        UserForm f = new UserForm();
        f.setId(u.getId()); f.setFullName(u.getFullName()); f.setEmail(u.getEmail()); f.setPhone(u.getPhone());
        f.setRoleNames(u.getRoles().stream().map(Role::getRoleName).collect(Collectors.toList()));
        return f;
    }

    @Transactional
    public User save(UserForm f) {
        boolean create = f.getId() == null;
        String email = f.getEmail().trim().toLowerCase();
        users.findByEmailIgnoreCase(email).filter(o -> !o.getId().equals(f.getId()))
                .ifPresent(o -> { throw new BusinessRuleException("That email is already in use."); });
        if (f.getRoleNames() == null || f.getRoleNames().isEmpty()) { throw new BusinessRuleException("Assign at least one role."); }
        String pw = Strings.blankToNull(f.getPassword());
        if (create && (pw == null || pw.length() < MIN_PASSWORD)) { throw new BusinessRuleException("Password must be at least " + MIN_PASSWORD + " characters."); }
        if (pw != null && pw.length() < MIN_PASSWORD) { throw new BusinessRuleException("Password must be at least " + MIN_PASSWORD + " characters."); }
        User u = create ? new User() : get(f.getId());
        Set<String> oldRoles = u.getRoles().stream().map(Role::getRoleName).collect(Collectors.toSet());
        u.setFullName(f.getFullName().trim());
        u.setEmail(email);
        u.setPhone(Strings.blankToNull(f.getPhone()));
        if (create) { u.setStatus(Statuses.ACTIVE); }
        if (pw != null) { u.setPassword(encoder.encode(pw)); }
        Set<Role> newRoles = new HashSet<>();
        for (String r : f.getRoleNames()) { newRoles.add(roles.findByRoleName(r).orElseThrow(() -> new BusinessRuleException("Unknown role " + r))); }
        if (!create && u.getId().equals(CurrentUser.id()) && newRoles.stream().noneMatch(r -> "ADMIN".equals(r.getRoleName()))) {
            throw new BusinessRuleException("You cannot remove your own administrator role.");
        }
        u.setRoles(newRoles);
        u = users.save(u);
        audit.log(create ? "USER_CREATED" : "USER_UPDATED", "User", u.getId(),
                create ? null : Map.of("roles", String.join(",", oldRoles)),
                Map.of("email", email, "roles", newRoles.stream().map(Role::getRoleName).sorted().collect(Collectors.joining(",")), "passwordChanged", pw != null));
        return u;
    }

    @Transactional
    public void toggleActive(Long id) {
        User u = get(id);
        if (u.getId().equals(CurrentUser.id())) { throw new BusinessRuleException("You cannot deactivate your own account."); }
        String old = u.getStatus();
        u.setStatus(u.isActive() ? Statuses.INACTIVE : Statuses.ACTIVE);
        audit.log("USER_STATUS_CHANGED", "User", id, Map.of("status", old), Map.of("status", u.getStatus()));
    }

    @Transactional(readOnly = true)
    public ProfileForm profile() {
        User u = get(CurrentUser.id());
        ProfileForm p = new ProfileForm();
        p.setFullName(u.getFullName()); p.setPhone(u.getPhone());
        return p;
    }

    @Transactional
    public void updateProfile(ProfileForm p) {
        User u = get(CurrentUser.id());
        u.setFullName(p.getFullName().trim());
        u.setPhone(Strings.blankToNull(p.getPhone()));
        String np = Strings.blankToNull(p.getNewPassword());
        if (np != null) {
            if (np.length() < MIN_PASSWORD) { throw new BusinessRuleException("New password must be at least " + MIN_PASSWORD + " characters."); }
            if (p.getCurrentPassword() == null || !encoder.matches(p.getCurrentPassword(), u.getPassword())) {
                throw new BusinessRuleException("Current password is incorrect.");
            }
            u.setPassword(encoder.encode(np));
        }
        audit.log("PROFILE_UPDATED", "User", u.getId(), null, Map.of("passwordChanged", np != null));
    }
}
