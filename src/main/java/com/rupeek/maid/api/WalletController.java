package com.rupeek.maid.api;

import com.rupeek.maid.domain.Money;
import com.rupeek.maid.service.payment.gateway.WalletPaymentGateway;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.Map;

/**
 * Convenience endpoints for exercising the wallet gateway (top up, read balance). A real
 * wallet would be its own service; this exists so the "payment declined" path is reachable
 * from the API.
 */
@RestController
@RequestMapping("/api/v1/wallet")
public class WalletController {

    private final WalletPaymentGateway wallet;

    public WalletController(WalletPaymentGateway wallet) {
        this.wallet = wallet;
    }

    @PostMapping("/{customerId}/credits")
    public Map<String, Object> credit(@PathVariable String customerId, @RequestParam BigDecimal amount) {
        wallet.credit(customerId, Money.of(amount));
        return Map.of("customerId", customerId, "balance", wallet.balanceOf(customerId).amount());
    }

    @GetMapping("/{customerId}")
    public Map<String, Object> balance(@PathVariable String customerId) {
        return Map.of("customerId", customerId, "balance", wallet.balanceOf(customerId).amount());
    }
}
