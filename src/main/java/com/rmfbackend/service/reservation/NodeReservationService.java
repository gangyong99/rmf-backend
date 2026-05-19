package com.rmfbackend.service.reservation;

import com.rmfbackend.domain.entity.NodeReservation;
import com.rmfbackend.domain.enums.ReservationStatus;
import com.rmfbackend.domain.enums.ReservationType;
import com.rmfbackend.exception.BusinessException;
import com.rmfbackend.exception.ErrorCode;
import com.rmfbackend.repository.NodeReservationRepository;
import com.rmfbackend.support.IdGenerator;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class NodeReservationService {

    private final NodeReservationRepository repository;
    private final IdGenerator idGenerator;

    public void reserve(String orderId, String nodeId, ReservationType type, String cartId, Instant now) {
        try {
            repository.saveAndFlush(NodeReservation.builder()
                .reservationId(idGenerator.reservationId())
                .nodeId(nodeId)
                .reservationType(type)
                .orderId(orderId)
                .cartId(cartId)
                .status(ReservationStatus.ACTIVE)
                .reservedAt(now)
                .build());
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(ErrorCode.NODE_ALREADY_RESERVED,
                "active reservation already exists for node=" + nodeId + " type=" + type);
        }
    }

    public int release(String orderId, ReservationType type, Instant now) {
        return repository.releaseByOrderAndType(orderId, type, now);
    }

    public int releaseAll(String orderId, Instant now) {
        return repository.releaseAllByOrder(orderId, now);
    }
}
