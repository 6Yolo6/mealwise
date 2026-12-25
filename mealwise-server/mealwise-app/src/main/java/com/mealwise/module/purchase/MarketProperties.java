package com.mealwise.module.purchase;

import java.net.URI;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.util.StringUtils;

@ConfigurationProperties("mealwise.market")
public record MarketProperties(Partner dingdong, Partner meituan) {
    public record Partner(String endpoint, String token, String cartHost, String appId) {
        boolean enabled() {
            if (!StringUtils.hasText(token) || !StringUtils.hasText(cartHost) || !StringUtils.hasText(endpoint)) {
                return false;
            }
            try {
                return secure(URI.create(endpoint)) && cartHost.matches("[a-zA-Z0-9.-]+")
                        && token.matches("[!-~]+") && (!StringUtils.hasText(appId) || appId.matches("wx[0-9a-zA-Z]{16}"));
            } catch (IllegalArgumentException invalid) {
                return false;
            }
        }

        boolean allows(String url) {
            if (!StringUtils.hasText(url) || url.length() > 4096) return false;
            URI uri = URI.create(url);
            return secure(uri) && (uri.getPort() == -1 || uri.getPort() == 443)
                    && cartHost.equalsIgnoreCase(uri.getHost());
        }

        private static boolean secure(URI uri) {
            return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null && uri.getRawUserInfo() == null;
        }

        @Override
        public String toString() {
            return "Partner[enabled=" + enabled() + "]";
        }
    }
}
