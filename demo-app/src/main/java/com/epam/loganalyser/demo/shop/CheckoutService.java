package com.epam.loganalyser.demo.shop;

import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * Deliberately buggy: a guest checkout has no cart, and nothing checks for it.
 */
@Service
public class CheckoutService {

    private final Map<String, List<String>> cartsByCustomer = Map.of("alice", List.of("SKU-1", "SKU-2"));

    public int checkout(String customerId) {
        List<String> cart = cartsByCustomer.get(customerId);
        return cart.size();
    }
}
