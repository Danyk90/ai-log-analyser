package com.epam.loganalyser.server.fingerprint;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class FingerprinterTest {

    private static final String NPE_TRACE = """
            java.lang.NullPointerException: Cannot invoke "Cart.getItems()" because "cart" is null
            \tat com.shop.order.service.CheckoutService.checkout(CheckoutService.java:42)
            \tat com.shop.order.web.CheckoutController.post(CheckoutController.java:18)
            """;

    private final Fingerprinter fingerprinter = new Fingerprinter();

    @Test
    void isSixteenHexCharacters() {
        assertThat(fingerprinter.fingerprint("order-service", "java.lang.NullPointerException", NPE_TRACE))
                .hasSize(Fingerprinter.LENGTH)
                .matches("[0-9a-f]+");
    }

    @Test
    void isStableWhenLineNumbersChange() {
        String moved = NPE_TRACE.replace(":42)", ":57)").replace(":18)", ":21)");

        assertThat(fingerprinter.fingerprint("order-service", "java.lang.NullPointerException", moved))
                .isEqualTo(fingerprinter.fingerprint("order-service", "java.lang.NullPointerException", NPE_TRACE));
    }

    @Test
    void ignoresExceptionMessage() {
        String otherMessage = NPE_TRACE.replace("\"cart\" is null", "\"order\" is null");

        assertThat(fingerprinter.fingerprint("order-service", "java.lang.NullPointerException", otherMessage))
                .isEqualTo(fingerprinter.fingerprint("order-service", "java.lang.NullPointerException", NPE_TRACE));
    }

    @Test
    void ignoresGeneratedLambdaNames() {
        String first = "java.lang.IllegalStateException\n\tat com.shop.Foo$$Lambda/0x0000012a.run(Unknown Source)";
        String second = "java.lang.IllegalStateException\n\tat com.shop.Foo$$Lambda/0x0000099f.run(Unknown Source)";

        assertThat(fingerprinter.fingerprint("app", "java.lang.IllegalStateException", first))
                .isEqualTo(fingerprinter.fingerprint("app", "java.lang.IllegalStateException", second));
    }

    @Test
    void differsForDifferentExceptionClass() {
        assertThat(fingerprinter.fingerprint("order-service", "java.lang.IllegalStateException", NPE_TRACE))
                .isNotEqualTo(fingerprinter.fingerprint("order-service", "java.lang.NullPointerException", NPE_TRACE));
    }

    @Test
    void differsForDifferentApp() {
        assertThat(fingerprinter.fingerprint("payment-service", "java.lang.NullPointerException", NPE_TRACE))
                .isNotEqualTo(fingerprinter.fingerprint("order-service", "java.lang.NullPointerException", NPE_TRACE));
    }

    @Test
    void differsForDifferentCallSite() {
        String otherMethod = NPE_TRACE.replace("CheckoutService.checkout", "CheckoutService.applyVoucher");

        assertThat(fingerprinter.fingerprint("order-service", "java.lang.NullPointerException", otherMethod))
                .isNotEqualTo(fingerprinter.fingerprint("order-service", "java.lang.NullPointerException", NPE_TRACE));
    }
}
