package com.pharmasmart.controller;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import com.pharmasmart.dto.CheckoutRequest;
import com.pharmasmart.dto.CheckoutResult;
import com.pharmasmart.dto.PosDtos.FefoPreview;
import com.pharmasmart.dto.PosDtos.MedicineLookup;
import com.pharmasmart.exception.BusinessRuleException;
import com.pharmasmart.security.CurrentUser;
import com.pharmasmart.service.PosLookupService;
import com.pharmasmart.service.SalesCheckoutFacade;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** JSON endpoints behind the billing screen (documented in Swagger UI). */
@RestController
@RequestMapping("/api")
public class PosApiController {
    private final PosLookupService lookup;
    private final SalesCheckoutFacade checkout;

    public PosApiController(PosLookupService lookup, SalesCheckoutFacade checkout) { this.lookup = lookup; this.checkout = checkout; }

    @GetMapping("/medicines/search")
    public List<MedicineLookup> search(@RequestParam String q) { return lookup.search(q); }

    @GetMapping("/fefo/preview")
    public FefoPreview preview(@RequestParam Long medicineId, @RequestParam String unit, @RequestParam BigDecimal quantity,
                               @RequestParam(required = false) Long batchId) {
        return lookup.preview(medicineId, unit, quantity, batchId);
    }

    @PostMapping("/sales/checkout")
    public CheckoutResult checkout(@Valid @RequestBody CheckoutRequest request) {
        return checkout.checkout(request, CurrentUser.id());
    }

    @ExceptionHandler(BusinessRuleException.class)
    public ResponseEntity<Map<String, String>> businessRule(BusinessRuleException ex) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY).body(Map.of("message", ex.getMessage()));
    }
}
