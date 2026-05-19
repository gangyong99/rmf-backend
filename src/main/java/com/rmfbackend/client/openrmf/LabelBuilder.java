package com.rmfbackend.client.openrmf;

import com.rmfbackend.domain.enums.OrderType;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

@Component
public class LabelBuilder {

    public static final String REQUESTER = "backend-fms";

    public List<String> forCartOrder(String orderId, OrderType orderType, String cartId) {
        List<String> labels = new ArrayList<>(4);
        labels.add("source=BACKEND");
        labels.add("backend_order_id=" + orderId);
        labels.add("order_type=" + orderType.name());
        if (cartId != null) {
            labels.add("cart_id=" + cartId);
        }
        return labels;
    }
}
