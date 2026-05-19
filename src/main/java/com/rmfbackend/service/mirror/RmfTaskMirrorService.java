package com.rmfbackend.service.mirror;

import com.rmfbackend.client.openrmf.dto.response.TaskStateDto;
import com.rmfbackend.repository.RmfTaskMirrorUpsertDao;
import com.rmfbackend.repository.RmfTaskMirrorUpsertDao.MirrorUpsert;
import com.rmfbackend.service.mirror.TaskSourceClassifier.Classification;
import com.rmfbackend.support.Clock;
import com.rmfbackend.support.JsonUtil;
import java.time.Instant;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class RmfTaskMirrorService {

    private static final Set<String> TERMINAL_RMF_STATUS = Set.of(
        "completed", "canceled", "killed", "failed");

    private final RmfTaskMirrorUpsertDao upsertDao;
    private final TaskSourceClassifier classifier;
    private final JsonUtil jsonUtil;
    private final Clock clock;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Classification upsert(TaskStateDto state) {
        if (state == null || state.booking() == null || state.booking().id() == null) {
            log.warn("Skip mirror upsert: missing booking.id");
            return new Classification(com.rmfbackend.domain.enums.RmfSourceType.UNKNOWN, null, null, null);
        }
        Classification cls = classifier.classify(state);
        Instant now = clock.now();
        boolean terminal = state.status() != null && TERMINAL_RMF_STATUS.contains(state.status());

        upsertDao.upsert(new MirrorUpsert(
            state.booking().id(),
            cls.sourceType().name(),
            cls.linkedOrderId(),
            state.booking().requester(),
            jsonUtil.toJson(state.booking().labels()),
            cls.markerBackendOrderId(),
            cls.markerSource(),
            state.category(),
            state.status(),
            state.dispatch() != null ? state.dispatch().status() : null,
            state.assignedTo() != null ? state.assignedTo().group() : null,
            state.assignedTo() != null ? state.assignedTo().name() : null,
            null,
            jsonUtil.toJson(state),
            millisToInstant(state.unixMillisStartTime()),
            millisToInstant(state.unixMillisFinishTime()),
            terminal ? now : null,
            now,
            now
        ));
        return cls;
    }

    private Instant millisToInstant(Long millis) {
        return millis == null ? null : Instant.ofEpochMilli(millis);
    }
}
