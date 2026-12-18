package com.pharmasmart.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.pharmasmart.constants.BatchStatus;
import com.pharmasmart.constants.Statuses;
import com.pharmasmart.entity.AuditLog;
import com.pharmasmart.entity.ExpiryAction;
import com.pharmasmart.entity.MedicineBatch;
import com.pharmasmart.exception.BusinessRuleException;
import com.pharmasmart.exception.ResourceNotFoundException;
import com.pharmasmart.repository.AuditLogRepository;
import com.pharmasmart.repository.ExpiryActionRepository;
import com.pharmasmart.repository.MedicineBatchRepository;
import com.pharmasmart.repository.UserRepository;
import com.pharmasmart.security.CurrentUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Expiry-to-action workflow. An action starts OPEN, becomes DECIDED when the
 * inventory manager picks SUPPLIER_RETURN, DISCOUNT, TRANSFER or WRITE_OFF, and
 * COMPLETED once the stock effect has happened (a discount completes at once).
 * Every transition is audited, which gives the decision history.
 */
@Service
public class ExpiryService {
	public static final Set<String> TYPES = Set.of("SUPPLIER_RETURN", "DISCOUNT", "TRANSFER", "WRITE_OFF");
	private static final List<String> LIVE = List.of(Statuses.OPEN, Statuses.DECIDED);

	private final MedicineBatchRepository batches;
	private final ExpiryActionRepository actions;
	private final AuditLogRepository audits;
	private final UserRepository users;
	private final StockLedgerService ledger;
	private final ReturnsService returns;
	private final AuditService audit;
	private final NotificationService notifications;
	private final EmailService email;
	private final Clock clock;

	public ExpiryService(MedicineBatchRepository batches, ExpiryActionRepository actions, AuditLogRepository audits,
			UserRepository users, StockLedgerService ledger, ReturnsService returns, AuditService audit,
			NotificationService notifications, EmailService email, Clock businessClock) {
		this.batches = batches;
		this.actions = actions;
		this.audits = audits;
		this.users = users;
		this.ledger = ledger;
		this.returns = returns;
		this.audit = audit;
		this.notifications = notifications;
		this.email = email;
		this.clock = businessClock;
	}

	public record Row(MedicineBatch batch, long daysLeft, BigDecimal value, ExpiryAction action) {
	}

	/**
	 * @param window 30, 60 or 90 (days ahead), or 0 for stock that has already
	 *               expired
	 */
	@Transactional(readOnly = true)
	public List<Row> overview(int window) {
		LocalDate today = LocalDate.now(clock);
		List<MedicineBatch> list = window == 0 ? batches.findExpiredWithStock(today)
				: batches.findExpiring(today, today.plusDays(window));
		return list.stream().map(b -> new Row(b, java.time.temporal.ChronoUnit.DAYS.between(today, b.getExpiryDate()),
				valueOf(b), actions.findFirstByBatchIdAndStatusIn(b.getId(), LIVE).orElse(null))).toList();
	}

	@Transactional(readOnly = true)
	public ExpiryAction get(Long id) {
		ExpiryAction a = actions.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Expiry action not found"));
		a.getBatch().getMedicine().getMedicineName();
		return a;
	}

	@Transactional(readOnly = true)
	public List<AuditLog> history(Long id) {
		return audits.history("ExpiryAction", id);
	}

	@Transactional(readOnly = true)
	public List<ExpiryAction> live() {
		return actions.findByStatuses(LIVE);
	}

	@Transactional
	public ExpiryAction open(Long batchId) {
		MedicineBatch b = batches.findById(batchId).orElseThrow(() -> new ResourceNotFoundException("Batch not found"));
		return actions.findFirstByBatchIdAndStatusIn(batchId, LIVE).orElseGet(() -> {
			ExpiryAction a = new ExpiryAction();
			a.setBatch(b);
			a.setValueAtRisk(valueOf(b));
			a.setStatus(Statuses.OPEN);
			a = actions.save(a);
			audit.log("EXPIRY_ACTION_OPENED", "ExpiryAction", a.getId(), null,
					Map.of("batch", b.getBatchNumber(), "valueAtRisk", a.getValueAtRisk()));
			return a;
		});
	}

	@Transactional
	public void decide(Long id, String type, String remarks, BigDecimal discountPercent, Long supplierId) {
		ExpiryAction a = actions.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Expiry action not found"));
		if (!Statuses.OPEN.equals(a.getStatus())) {
			throw new BusinessRuleException("A decision has already been recorded.");
		}
		if (!TYPES.contains(type)) {
			throw new BusinessRuleException("Choose a valid action.");
		}
		if ("SUPPLIER_RETURN".equals(type) && supplierId == null) {
			throw new BusinessRuleException("Select the supplier to return to.");
		}
		a.setActionType(type);
		a.setRemarks(remarks);
		a.setDecidedBy(users.getReferenceById(CurrentUser.id()));
		a.setDecisionDate(LocalDateTime.now(clock));
		a.setStatus(Statuses.DECIDED);
		audit.log("EXPIRY_ACTION_DECIDED", "ExpiryAction", id, Map.of("status", Statuses.OPEN),
				Map.of("status", Statuses.DECIDED, "type", type, "remarks", remarks == null ? "" : remarks));
		if ("DISCOUNT".equals(type)) {
			if (discountPercent == null || discountPercent.signum() <= 0
					|| discountPercent.compareTo(BigDecimal.valueOf(90)) > 0) {
				throw new BusinessRuleException("Enter a discount between 0 and 90 percent.");
			}
			MedicineBatch b = batches.lockById(a.getBatch().getId()).orElseThrow();
			BigDecimal old = b.getSellingPrice();
			BigDecimal cut = old.multiply(BigDecimal.valueOf(100).subtract(discountPercent))
					.divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP);
			b.setSellingPrice(cut);
			audit.log("PRICE_CHANGE", "MedicineBatch", b.getId(), Map.of("sellingPerBase", old),
					Map.of("sellingPerBase", cut, "reason", "expiry discount " + discountPercent + "%"));
			complete(a, "Discount of " + discountPercent + "% applied");
		} else if ("SUPPLIER_RETURN".equals(type)) {
			execute(id, supplierId);
		}
	}

	/** Performs the stock effect of a decided action. */
	@Transactional
	public void execute(Long id, Long supplierId) {
		ExpiryAction a = actions.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Expiry action not found"));
		if (!Statuses.DECIDED.equals(a.getStatus())) {
			throw new BusinessRuleException("Only decided actions can be executed.");
		}
		MedicineBatch b = batches.lockById(a.getBatch().getId()).orElseThrow();
		a.setValueAtRisk(valueOf(b));
		BigDecimal qty = b.getAvailableQuantity();
		switch (a.getActionType()) {
		case "WRITE_OFF" -> {
			ledger.move(b, Statuses.MV_WRITE_OFF, qty.negate(), "EXPIRY_ACTION", id, CurrentUser.id(), a.getRemarks());
			if (b.getExpiryDate().isBefore(LocalDate.now(clock))) {
				b.setStatus(BatchStatus.EXPIRED);
			}
			complete(a, "Written off " + qty.stripTrailingZeros().toPlainString() + " base units");
		}
		case "TRANSFER" -> {
			ledger.move(b, Statuses.MV_TRANSFER_OUT, qty.negate(), "EXPIRY_ACTION", id, CurrentUser.id(),
					a.getRemarks());
			complete(a, "Transferred out " + qty.stripTrailingZeros().toPlainString() + " base units");
		}
		case "SUPPLIER_RETURN" -> {
			if (supplierId == null) {
				throw new BusinessRuleException("Select the supplier to return to.");
			}
			var pr = returns.returnWholeBatch(supplierId, b.getId(),
					"Expiry return: " + (a.getRemarks() == null ? "" : a.getRemarks()));
			complete(a, "Returned to supplier as " + pr.getReturnNumber());
		}
		default -> throw new BusinessRuleException("Nothing to execute for this action.");
		}
	}

	@Transactional
	public void cancel(Long id, String reason) {
		ExpiryAction a = actions.findById(id)
				.orElseThrow(() -> new ResourceNotFoundException("Expiry action not found"));
		if (!LIVE.contains(a.getStatus())) {
			throw new BusinessRuleException("This action is already closed.");
		}
		String old = a.getStatus();
		a.setStatus(Statuses.CANCELLED);
		audit.log("EXPIRY_ACTION_CANCELLED", "ExpiryAction", id, Map.of("status", old),
				Map.of("status", Statuses.CANCELLED, "reason", reason == null ? "" : reason));
	}

	private void complete(ExpiryAction a, String note) {
		String old = a.getStatus();
		a.setStatus(Statuses.COMPLETED);
		audit.log("EXPIRY_ACTION_COMPLETED", "ExpiryAction", a.getId(), Map.of("status", old),
				Map.of("status", Statuses.COMPLETED, "result", note));
	}

	/**
	 * Nightly job body: flips batches past their expiry to EXPIRED, opens an action
	 * for every batch that expires within 90 days, refreshes the value at risk, and
	 * raises one notification per run.
	 */
	@Transactional
	public int runMonitoring() {
		LocalDate today = LocalDate.now(clock);
		batches.findActivePastExpiry(today).forEach(b -> {
			b.setStatus(BatchStatus.EXPIRED);
			audit.logAs(null, "BATCH_EXPIRED", "MedicineBatch", b.getId(), Map.of("status", "ACTIVE"),
					Map.of("status", "EXPIRED"));
		});
		int opened = 0;
		BigDecimal[] bands = { BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO };
		for (MedicineBatch b : batches.findExpiring(today, today.plusDays(90))) {
			BigDecimal v = valueOf(b);
			long days = java.time.temporal.ChronoUnit.DAYS.between(today, b.getExpiryDate());
			bands[days <= 30 ? 0 : days <= 60 ? 1 : 2] = bands[days <= 30 ? 0 : days <= 60 ? 1 : 2].add(v);
			ExpiryAction existing = actions.findFirstByBatchIdAndStatusIn(b.getId(), LIVE).orElse(null);
			if (existing == null) {
				ExpiryAction a = new ExpiryAction();
				a.setBatch(b);
				a.setValueAtRisk(v);
				a.setStatus(Statuses.OPEN);
				a = actions.save(a);
				audit.logAs(null, "EXPIRY_ACTION_OPENED", "ExpiryAction", a.getId(), null,
						Map.of("batch", b.getBatchNumber(), "valueAtRisk", v));
				opened++;
			} else if (Statuses.OPEN.equals(existing.getStatus())) {
				existing.setValueAtRisk(v);
			}
		}
		BigDecimal total = bands[0].add(bands[1]).add(bands[2]);
		if (total.signum() > 0 && !notifications.raisedToday("EXPIRY", "SUMMARY", 0L)) {
			String msg = "Stock at risk within 30 days: " + bands[0] + ", 31-60 days: " + bands[1] + ", 61-90 days: "
					+ bands[2] + " (at purchase cost).";
			notifications.notifyAll("EXPIRY", "Expiry value at risk: " + total,
					msg + " " + opened + " new action(s) opened.", "SUMMARY", 0L);
			email.sendToAdmins("PharmaSmart expiry digest", msg);
		}
		return opened;
	}

	private static BigDecimal valueOf(MedicineBatch b) {
		return b.getAvailableQuantity().multiply(b.getPurchasePrice()).setScale(2, RoundingMode.HALF_UP);
	}
}
