package com.pharmasmart.service;

import java.util.List;

import com.pharmasmart.entity.Payment;
import com.pharmasmart.entity.Sale;
import com.pharmasmart.entity.SaleItem;
import com.pharmasmart.exception.ResourceNotFoundException;
import com.pharmasmart.repository.PaymentRepository;
import com.pharmasmart.repository.SaleItemRepository;
import com.pharmasmart.repository.SaleRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SalesQueryService {
    private final SaleRepository sales;
    private final SaleItemRepository items;
    private final PaymentRepository payments;

    public SalesQueryService(SaleRepository sales, SaleItemRepository items, PaymentRepository payments) {
        this.sales = sales; this.items = items; this.payments = payments;
    }

    public record Detail(Sale sale, List<SaleItem> items, List<Payment> payments) { }

    @Transactional(readOnly = true)
    public Page<Sale> search(String q, int page) {
        return sales.search(q == null ? "" : q.trim(), PageRequest.of(Math.max(page, 0), 15, Sort.by(Sort.Direction.DESC, "id")));
    }

    @Transactional(readOnly = true)
    public Detail detail(Long id) {
        Sale s = sales.findById(id).orElseThrow(() -> new ResourceNotFoundException("Invoice " + id + " not found"));
        s.getCashier().getFullName();
        if (s.getCustomer() != null) { s.getCustomer().getCustomerName(); }
        return new Detail(s, items.findBySale(id), payments.findBySaleId(id));
    }
}
