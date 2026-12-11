package com.epam.loganalyser.demo.shop;

import org.springframework.stereotype.Service;

/**
 * Deliberately buggy: the loop runs one past the last warehouse when none has enough stock.
 */
@Service
public class StockAllocator {

    private final int[] stockPerWarehouse = {2, 0, 1};

    public int allocate(int quantity) {
        for (int i = 0; i <= stockPerWarehouse.length; i++) {
            if (stockPerWarehouse[i] >= quantity) {
                return i;
            }
        }
        return -1;
    }
}
