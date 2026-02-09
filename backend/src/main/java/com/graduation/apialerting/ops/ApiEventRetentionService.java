package com.graduation.apialerting.ops;

import com.graduation.apialerting.ingest.ApiEventRepository;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
public class ApiEventRetentionService {

    private final ApiEventRetentionProperties props;
    private final ApiEventRepository apiEventRepository;

    public ApiEventRetentionService(ApiEventRetentionProperties props, ApiEventRepository apiEventRepository) {
        this.props = props;
        this.apiEventRepository = apiEventRepository;
    }

    @Scheduled(fixedDelayString = "${ops.api-event-retention.fixed-delay-ms:3600000}")
    public void scheduledCleanup() {
        if (!props.isEnabled()) {
            return;
        }
        cleanupOnce(props.isDryRun());
    }

    public CleanupResult cleanupOnce(boolean dryRun) {
        Instant now = Instant.now();
        Instant cutoff = now.minus(props.getKeepDays(), ChronoUnit.DAYS);

        long eligible = apiEventRepository.countBeforeOccurredAt(cutoff);
        int batchSize = Math.max(1, props.getBatchSize());
        int maxDelete = Math.max(1, props.getMaxDeletePerRun());

        if (eligible <= 0) {
            return new CleanupResult(now, cutoff, 0, 0, dryRun, true);
        }

        if (dryRun) {
            int wouldDelete = (int) Math.min(eligible, (long) maxDelete);
            return new CleanupResult(now, cutoff, eligible, wouldDelete, true, false);
        }

        int deletedTotal = 0;
        while (deletedTotal < maxDelete) {
            int remainingBudget = maxDelete - deletedTotal;
            int fetch = Math.min(batchSize, remainingBudget);

            List<Long> ids = apiEventRepository.findIdsToDeleteBeforeOccurredAt(
                    cutoff,
                    PageRequest.of(0, fetch)
            );
            if (ids.isEmpty()) {
                break;
            }

            int deleted = apiEventRepository.deleteByIdIn(ids);
            if (deleted <= 0) {
                break;
            }
            deletedTotal += deleted;

            if (ids.size() < fetch) {
                break;
            }
        }

        return new CleanupResult(now, cutoff, eligible, deletedTotal, dryRun, false);
    }

    public RetentionStatus getStatus() {
        Instant now = Instant.now();
        Instant cutoff = now.minus(props.getKeepDays(), ChronoUnit.DAYS);

        long total = apiEventRepository.count();
        long eligible = apiEventRepository.countBeforeOccurredAt(cutoff);

        Instant min = apiEventRepository.minOccurredAt();
        Instant max = apiEventRepository.maxOccurredAt();

        return new RetentionStatus(
                now,
                props.isEnabled(),
                props.getKeepDays(),
                props.getFixedDelayMs(),
                props.getBatchSize(),
                props.getMaxDeletePerRun(),
                props.isDryRun(),
                cutoff,
                total,
                eligible,
                min,
                max
        );
    }

    @Schema(description = "api_event 数据保留/清理任务状态")
    public record RetentionStatus(
            @Schema(description = "当前服务器时间") Instant now,
            @Schema(description = "是否启用", example = "true") boolean enabled,
            @Schema(description = "保留天数", example = "30") int keepDays,
            @Schema(description = "执行间隔（毫秒）", example = "3600000") long fixedDelayMs,
            @Schema(description = "批大小", example = "1000") int batchSize,
            @Schema(description = "单次最多删除条数", example = "100000") int maxDeletePerRun,
            @Schema(description = "是否演练（不实际删除）", example = "false") boolean dryRun,
            @Schema(description = "删除截止时间（早于该时间的事件可清理）") Instant cutoff,
            @Schema(description = "事件总数", example = "1200000") long totalEvents,
            @Schema(description = "可清理事件数", example = "200000") long eligibleToDelete,
            @Schema(description = "最早事件发生时间（可为空）") Instant minOccurredAt,
            @Schema(description = "最晚事件发生时间（可为空）") Instant maxOccurredAt
    ) {
    }

    @Schema(description = "手动/定时清理执行结果")
    public record CleanupResult(
            @Schema(description = "执行时间") Instant now,
            @Schema(description = "清理截止时间") Instant cutoff,
            @Schema(description = "执行前可清理事件数", example = "200000") long eligibleBefore,
            @Schema(description = "本次删除条数（dryRun 时为将要删除条数）", example = "1000") int deleted,
            @Schema(description = "是否演练", example = "false") boolean dryRun,
            @Schema(description = "是否无操作（没有可删除数据）", example = "false") boolean noop
    ) {
    }
}
