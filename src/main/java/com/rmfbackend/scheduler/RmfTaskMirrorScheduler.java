package com.rmfbackend.scheduler;

import com.rmfbackend.client.openrmf.OpenRmfClient;
import com.rmfbackend.client.openrmf.dto.response.TaskStateDto;
import com.rmfbackend.config.SchedulerProperties;
import com.rmfbackend.service.mirror.RmfTaskMirrorService;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class RmfTaskMirrorScheduler {

    private static final String NON_TERMINAL_STATUSES = "queued,underway,delayed,standby";

    private final OpenRmfClient openRmfClient;
    private final RmfTaskMirrorService mirrorService;
    private final SchedulerProperties props;

    @Scheduled(fixedDelayString = "${rmf.poll.mirror-interval-ms:7000}")
    public void pollAllNonTerminal() {
        try {
            List<TaskStateDto> tasks = openRmfClient.listTasks(Map.of(
                "status", NON_TERMINAL_STATUSES,
                "limit", String.valueOf(props.getMirrorPageSize())
            ));
            if (tasks == null || tasks.isEmpty()) {
                log.debug("Mirror poll: no active tasks");
                return;
            }
            int ok = 0;
            for (TaskStateDto state : tasks) {
                try {
                    mirrorService.upsert(state);
                    ok++;
                } catch (Exception e) {
                    String taskId = state.booking() != null ? state.booking().id() : "?";
                    log.warn("Mirror upsert failed for rmf_task_id={}: {}", taskId, e.getMessage());
                }
            }
            log.info("Mirror poll: upserted {}/{} tasks", ok, tasks.size());
        } catch (Exception e) {
            log.warn("Mirror poll iteration failed: {}", e.getMessage());
        }
    }
}
