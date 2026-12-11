package com.epam.loganalyser.demo.shop;

import org.springframework.stereotype.Service;

import java.net.SocketTimeoutException;

/**
 * Simulates a carrier API that does not answer within the read timeout.
 */
@Service
public class ShippingClient {

    static final int READ_TIMEOUT_MS = 2000;

    public String quote(String orderId) throws SocketTimeoutException {
        throw new SocketTimeoutException("Read timed out after " + READ_TIMEOUT_MS + " ms calling carrier quote API for " + orderId);
    }
}
