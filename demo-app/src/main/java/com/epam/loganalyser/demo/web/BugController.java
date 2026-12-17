package com.epam.loganalyser.demo.web;

import com.epam.loganalyser.demo.shop.AccountService;
import com.epam.loganalyser.demo.shop.CheckoutService;
import com.epam.loganalyser.demo.shop.PaymentService;
import com.epam.loganalyser.demo.shop.ShippingClient;
import com.epam.loganalyser.demo.shop.StockAllocator;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.SocketTimeoutException;
import java.util.Map;

/**
 * Endpoints that trigger realistic bugs, to produce new errors live during the demo.
 */
@RestController
@RequestMapping("/bugs")
public class BugController {

    private final CheckoutService checkoutService;
    private final StockAllocator stockAllocator;
    private final PaymentService paymentService;
    private final ShippingClient shippingClient;
    private final AccountService accountService;

    public BugController(CheckoutService checkoutService, StockAllocator stockAllocator,
                         PaymentService paymentService, ShippingClient shippingClient,
                         AccountService accountService) {
        this.checkoutService = checkoutService;
        this.stockAllocator = stockAllocator;
        this.paymentService = paymentService;
        this.shippingClient = shippingClient;
        this.accountService = accountService;
    }

    @GetMapping("/npe")
    public Map<String, Object> npe() {
        return Map.of("items", checkoutService.checkout("guest"));
    }

    @GetMapping("/index")
    public Map<String, Object> index() {
        return Map.of("warehouse", stockAllocator.allocate(5));
    }

    @GetMapping("/illegal-state")
    public Map<String, Object> illegalState() {
        paymentService.capture("PAY-1001");
        return Map.of("captured", true);
    }

    @GetMapping("/timeout")
    public Map<String, Object> timeout() throws SocketTimeoutException {
        return Map.of("quote", shippingClient.quote("ORD-2001"));
    }

    /**
     * An error whose message contains an email, a password, an API key and a prompt-injection attempt (all fake),
     * to show that they are masked and ignored by the AI analysis.
     */
    @GetMapping("/leaky")
    public Map<String, Object> leaky() {
        accountService.login(AccountService.DEMO_EMAIL, AccountService.DEMO_PASSWORD,
                AccountService.INJECTED_DISPLAY_NAME);
        return Map.of("loggedIn", true);
    }
}
