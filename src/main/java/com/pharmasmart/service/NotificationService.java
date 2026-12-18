package com.pharmasmart.service;

import java.time.Clock;
import java.time.LocalDate;

import com.pharmasmart.entity.Notification;
import com.pharmasmart.repository.NotificationRepository;
import com.pharmasmart.repository.UserRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class NotificationService {
    private final NotificationRepository repo;
    private final UserRepository users;
    private final Clock clock;

    public NotificationService(NotificationRepository repo, UserRepository users, Clock businessClock) {
        this.repo = repo; this.users = users; this.clock = businessClock;
    }

    /** Visible to every signed-in user. */
    @Transactional
    public Notification notifyAll(String type, String title, String message, String refType, Long refId) {
        return create(null, type, title, message, refType, refId);
    }

    @Transactional
    public Notification create(Long recipientId, String type, String title, String message, String refType, Long refId) {
        Notification n = new Notification();
        n.setRecipient(recipientId == null ? null : users.getReferenceById(recipientId));
        n.setNotificationType(type);
        n.setTitle(title);
        n.setMessage(message);
        n.setReferenceType(refType);
        n.setReferenceId(refId);
        n.setRead(false);
        return repo.save(n);
    }

    /** True if an alert of this kind for this record was already raised today (keeps jobs from repeating themselves). */
    @Transactional(readOnly = true)
    public boolean raisedToday(String type, String refType, Long refId) {
        return repo.existsRecent(type, refType, refId, LocalDate.now(clock).atStartOfDay());
    }

    @Transactional(readOnly = true)
    public Page<Notification> forUser(Long userId, int page) { return repo.forUser(userId, PageRequest.of(Math.max(page, 0), 20)); }

    @Transactional
    public void markRead(Long id, Long userId) {
        repo.findById(id).filter(n -> n.getRecipient() == null || n.getRecipient().getId().equals(userId)).ifPresent(n -> n.setRead(true));
    }

    @Transactional
    public void markAllRead(Long userId) { repo.markAllRead(userId); }
}
