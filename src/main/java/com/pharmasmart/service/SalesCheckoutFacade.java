package com.pharmasmart.service;

import com.pharmasmart.dto.CheckoutRequest;
import com.pharmasmart.dto.CheckoutResult;
import com.pharmasmart.repository.SaleRepository;
import org.springframework.stereotype.Service;

/**
 * Non-transactional entry point. If a concurrent request with the same idempotency key won the race,
 * this request fails (unique key violation or insufficient stock after waiting for the winner's locks);
 * the facade then returns the winner's sale instead of an error, so a double click never shows a failure.
 */
@Service
public class SalesCheckoutFacade {
    private final SalesService salesService;
    private final SaleRepository sales;

    public SalesCheckoutFacade(SalesService salesService, SaleRepository sales) {
        this.salesService = salesService;
        this.sales = sales;
    }

    public CheckoutResult checkout(CheckoutRequest request, Long userId) {
        try {
            return salesService.process(request, userId);
        } catch (RuntimeException ex) {
            return sales.findByIdempotencyKey(request.idempotencyKey())
                    .map(s -> new CheckoutResult(s.getId(), s.getInvoiceNumber(), s.getGrandTotal(), true))
                    .orElseThrow(() -> ex);
        }
    }
}
