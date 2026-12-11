package com.epam.loganalyser.demo.shop;

import org.springframework.stereotype.Service;

import java.util.Set;

/**
 * Deliberately buggy: a duplicate "order shipped" event captures an already captured payment.
 */
@Service
public class PaymentService {

    private final Set<String> capturedPayments = Set.of("PAY-1001");

    public void capture(String paymentId) {
        if (capturedPayments.contains(paymentId)) {
            throw new IllegalStateException("Payment " + paymentId + " already captured; cannot capture twice");
        }
    }
}
