package com.rmfbackend.support;

import com.github.f4b6a3.ulid.UlidCreator;
import org.springframework.stereotype.Component;

@Component
public class IdGenerator {

    public String newId(String prefix) {
        return prefix + UlidCreator.getUlid().toString();
    }

    public String orderId() {
        return newId("ORD_");
    }

    public String execId() {
        return newId("EXC_");
    }

    public String phaseExecId() {
        return newId("PEX_");
    }

    public String reservationId() {
        return newId("RSV_");
    }
}
