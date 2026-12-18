package com.pharmasmart.service;

import java.math.BigDecimal;

import com.pharmasmart.entity.MedicineBatch;
import com.pharmasmart.entity.StockMovement;
import com.pharmasmart.exception.InsufficientStockException;
import com.pharmasmart.repository.StockMovementRepository;
import com.pharmasmart.repository.UserRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * The only place that changes a batch's quantity. Every change writes a stock_movements row with the
 * before/after quantity, and the quantity can never go below zero. Callers must already hold the
 * batch row lock (the batch is passed in as a locked, managed entity).
 */
@Service
public class StockLedgerService {

    private final StockMovementRepository movements;
    private final UserRepository users;

    public StockLedgerService(StockMovementRepository movements, UserRepository users) {
        this.movements = movements;
        this.users = users;
    }

    /** @param delta signed change in base units (negative removes stock) */
    @Transactional(propagation = Propagation.MANDATORY)
    public StockMovement move(MedicineBatch batch, String type, BigDecimal delta, String refType, Long refId,
                              Long userId, String reason) {
        BigDecimal previous = batch.getAvailableQuantity();
        BigDecimal updated = previous.add(delta);
        if (updated.signum() < 0) {
            throw new InsufficientStockException("Batch " + batch.getBatchNumber() + " would go below zero.");
        }
        batch.setAvailableQuantity(updated);
        StockMovement m = new StockMovement();
        m.setBatch(batch);
        m.setMovementType(type);
        m.setQuantity(delta);
        m.setReferenceType(refType);
        m.setReferenceId(refId);
        m.setPreviousQuantity(previous);
        m.setNewQuantity(updated);
        m.setPerformedBy(userId == null ? null : users.getReferenceById(userId));
        m.setReason(reason);
        return movements.save(m);
    }
}
