package com.rmfbackend.api.rmf;

import com.rmfbackend.api.rmf.dto.RmfTaskMirrorResponse;
import com.rmfbackend.domain.enums.RmfSourceType;
import com.rmfbackend.exception.ErrorCode;
import com.rmfbackend.exception.NotFoundException;
import com.rmfbackend.repository.RmfTaskMirrorRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/rmf/tasks/mirror")
@RequiredArgsConstructor
public class RmfTaskMirrorController {

    private final RmfTaskMirrorRepository mirrorRepository;

    @GetMapping
    public Page<RmfTaskMirrorResponse> list(
        @RequestParam(required = false) RmfSourceType sourceType,
        @RequestParam(defaultValue = "0") int page,
        @RequestParam(defaultValue = "50") int size) {
        var pageable = PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "lastSeenAt"));
        if (sourceType != null) {
            return mirrorRepository.findAllBySourceType(sourceType, pageable)
                .map(RmfTaskMirrorResponse::from);
        }
        return mirrorRepository.findAll(pageable).map(RmfTaskMirrorResponse::from);
    }

    @GetMapping("/{rmfTaskId}")
    public RmfTaskMirrorResponse get(@PathVariable String rmfTaskId) {
        return mirrorRepository.findByRmfTaskId(rmfTaskId)
            .map(RmfTaskMirrorResponse::from)
            .orElseThrow(() -> new NotFoundException(ErrorCode.ORDER_NOT_FOUND,
                "rmfTaskId=" + rmfTaskId));
    }
}
