package com.rmfbackend.service.reservation;

import com.rmfbackend.domain.entity.Cart;
import com.rmfbackend.domain.enums.OrderType;
import com.rmfbackend.exception.BusinessException;
import com.rmfbackend.exception.ErrorCode;
import com.rmfbackend.repository.CartRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CartStateService {

    private final CartRepository cartRepository;

    public void markInTransit(String cartId) {
        Cart cart = cartRepository.findByIdForUpdate(cartId)
            .orElseThrow(() -> new BusinessException(ErrorCode.CART_NOT_FOUND, "cart=" + cartId));
        cart.markInTransit();
    }

    public void markAtDrop(String cartId, String dropNodeId, OrderType orderType) {
        Cart cart = cartRepository.findByIdForUpdate(cartId)
            .orElseThrow(() -> new BusinessException(ErrorCode.CART_NOT_FOUND, "cart=" + cartId));
        cart.markAtDrop(dropNodeId, orderType);
    }

    public void revertReservation(String cartId, OrderType orderType) {
        Cart cart = cartRepository.findByIdForUpdate(cartId)
            .orElseThrow(() -> new BusinessException(ErrorCode.CART_NOT_FOUND, "cart=" + cartId));
        cart.revertReservation(orderType);
    }
}
