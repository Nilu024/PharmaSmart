package com.pharmasmart.scheduler;

import com.pharmasmart.service.ExpiryService;
import com.pharmasmart.service.StockAlertService;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Background jobs. ShedLock guarantees each run happens once even with several application instances. */
@Component
@ConditionalOnProperty(name = "pharmasmart.scheduling.enabled", havingValue = "true", matchIfMissing = true)
public class ScheduledJobs {
    private static final Logger log = LoggerFactory.getLogger(ScheduledJobs.class);
    private final ExpiryService expiry;
    private final StockAlertService alerts;

    public ScheduledJobs(ExpiryService expiry, StockAlertService alerts) { this.expiry = expiry; this.alerts = alerts; }

    @Scheduled(cron = "0 30 1 * * *", zone = "${pharmasmart.timezone:Asia/Kolkata}")
    @SchedulerLock(name = "expiryMonitoring", lockAtMostFor = "PT15M", lockAtLeastFor = "PT1M")
    public void expiryMonitoring() {
        log.info("Expiry monitoring opened {} new action(s)", expiry.runMonitoring());
    }

    @Scheduled(cron = "0 15 */4 * * *", zone = "${pharmasmart.timezone:Asia/Kolkata}")
    @SchedulerLock(name = "lowStockMonitoring", lockAtMostFor = "PT10M", lockAtLeastFor = "PT1M")
    public void lowStock() {
        log.info("Low-stock monitoring raised {} alert(s)", alerts.runLowStock());
    }

    @Scheduled(cron = "0 0 2 * * *", zone = "${pharmasmart.timezone:Asia/Kolkata}")
    @SchedulerLock(name = "reorderSuggestions", lockAtMostFor = "PT15M", lockAtLeastFor = "PT1M")
    public void reorderSuggestions() {
        log.info("Reorder job created {} suggestion(s)", alerts.generateReorderSuggestions());
    }
}
