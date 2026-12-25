package com.mealwise.module.purchase;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mealwise.common.exception.BizException;
import com.mealwise.common.result.ErrorCode;
import java.util.List;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class MarketGatewayTest {
    private final ObjectMapper json = new ObjectMapper();

    @Test
    void reportsChannelsUnavailableUntilAnAuthorizedPartnerIsConfigured() {
        var gateway = new MarketGateway(new MarketProperties(null, null), json, request -> {
            throw new AssertionError("An unconfigured partner must not receive a request");
        });

        assertThat(gateway.channels()).containsExactly(
                new MarketGateway.Channel("dingdong", "叮咚买菜", false),
                new MarketGateway.Channel("meituan", "小象超市（美团买菜）", false));
        assertThatThrownBy(() -> gateway.preview("dingdong", List.of()))
                .isInstanceOf(BizException.class)
                .extracting(error -> ((BizException) error).getErrorCode())
                .isEqualTo(ErrorCode.MARKET_UNAVAILABLE);
    }

    @Test
    void acceptsOnlySecureAuthorizedPartnerHostsAndSafeCredentials() {
        var authorized = new MarketProperties.Partner("https://partner.example/api/cart", "secret-token",
                "cart.example", "wx1234567890abcdef");
        assertThat(authorized.enabled()).isTrue();
        assertThat(authorized.allows("https://cart.example/cart/abc?source=mealwise")).isTrue();
        assertThat(authorized.allows("http://cart.example/cart/abc")).isFalse();
        assertThat(authorized.allows("https://attacker.example/cart/abc")).isFalse();
        assertThat(authorized.allows("https://user@cart.example/cart/abc")).isFalse();
        assertThat(authorized.toString()).doesNotContain("secret-token");

        assertThat(new MarketProperties.Partner("http://partner.example/cart", "token", "cart.example", null)
                .enabled()).isFalse();
        assertThat(new MarketProperties.Partner("https://partner.example/cart", "token with space", "cart.example", null)
                .enabled()).isFalse();
    }
}
