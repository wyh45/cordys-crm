package cn.cordys.crm.health.job;

import cn.cordys.crm.health.service.HealthSyncService;
import jakarta.annotation.Resource;
import lombok.extern.slf4j.Slf4j;
import org.quartz.Job;
import org.quartz.JobExecutionContext;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;

@Component
@Slf4j
public class HealthSyncJob implements Job {

    @Resource
    private HealthSyncService healthSyncService;

    @Override
    public void execute(JobExecutionContext context) {
        LocalDate yesterday = LocalDate.now().minusDays(1);
        LocalDate latest = healthSyncService.getLatestSyncedDate();
        LocalDate start = latest != null ? latest.plusDays(1) : yesterday.minusDays(30);
        if (start.isAfter(yesterday)) {
            log.info("[HealthSyncJob] Already up-to-date, skip (latest={}, yesterday={})", latest, yesterday);
            return;
        }
        DateTimeFormatter fmt = DateTimeFormatter.ISO_LOCAL_DATE;
        log.info("[HealthSyncJob] Catch-up sync {} ~ {}", start, yesterday);
        try {
            HealthSyncService.SyncResult result = healthSyncService.syncByDateRange(start.format(fmt), yesterday.format(fmt));
            log.info("[HealthSyncJob] Synced {}~{}: total={} success={} fail={}",
                start, yesterday, result.getTotalRecords(), result.getSuccessCount(), result.getFailCount());
        } catch (Exception e) {
            log.error("[HealthSyncJob] Sync failed {}~{}: {}", start, yesterday, e.getMessage());
        }
    }
}
