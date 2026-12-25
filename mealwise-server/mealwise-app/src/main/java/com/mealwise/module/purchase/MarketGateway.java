package com.mealwise.module.purchase;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mealwise.common.exception.BizException;
import com.mealwise.common.result.ErrorCode;
import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.concurrent.TimeUnit;
import okhttp3.Call;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.RequestBody;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class MarketGateway {
    private static final int MAX_RESPONSE_BYTES = 16_384;
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private final MarketProperties config;
    private final ObjectMapper json;
    private final Call.Factory http;

    @Autowired
    public MarketGateway(MarketProperties config, ObjectMapper json) {
        this(config, json, new OkHttpClient.Builder().retryOnConnectionFailure(false)
                .followRedirects(false).callTimeout(5, TimeUnit.SECONDS).build());
    }

    MarketGateway(MarketProperties config, ObjectMapper json, Call.Factory http) {
        this.config = config;
        this.json = json;
        this.http = http;
    }

    public record Channel(String provider, String name, boolean enabled) {}
    public record Item(String name, BigDecimal quantity, String unit) {}
    public record Preview(String cartUrl, String appId, String miniProgramPath) {}
    private record CartRequest(String provider, List<Item> items) {}

    public List<Channel> channels() {
        return List.of(new Channel("dingdong", "叮咚买菜", configured(config.dingdong())),
                new Channel("meituan", "小象超市（美团买菜）", configured(config.meituan())));
    }

    public Preview preview(String provider, List<Item> items) {
        var partner = switch (provider) {
            case "dingdong" -> config.dingdong();
            case "meituan" -> config.meituan();
            default -> throw new BizException(ErrorCode.INVALID_PARAM, "不支持的超市");
        };
        if (!configured(partner)) throw new BizException(ErrorCode.MARKET_UNAVAILABLE, "超市尚未授权，请复制待购清单");
        try {
            var body = json.writeValueAsBytes(new CartRequest(provider, items));
            var request = new Request.Builder().url(partner.endpoint()).post(RequestBody.create(body, JSON))
                    .header("Authorization", "Bearer " + partner.token()).header("Accept", "application/json").build();
            try (var response = http.newCall(request).execute()) {
                if (!response.isSuccessful() || response.body() == null) throw new BizException(ErrorCode.MARKET_UNAVAILABLE);
                var bytes = response.body().byteStream().readNBytes(MAX_RESPONSE_BYTES + 1);
                if (bytes.length > MAX_RESPONSE_BYTES) throw new BizException(ErrorCode.MARKET_UNAVAILABLE);
                var reply = json.reader().with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS).readTree(bytes);
                var url = reply == null ? null : reply.path("cartUrl").textValue();
                if (!partner.allows(url)) throw new BizException(ErrorCode.MARKET_UNAVAILABLE);
                String path = reply.path("miniProgramPath").textValue();
                if (StringUtils.hasText(partner.appId()) && path != null && path.length() <= 2048
                        && path.matches("pages/[a-zA-Z0-9_/-]+(?:\\?[^\\s#]*)?")) {
                    return new Preview(url, partner.appId(), path);
                }
                return new Preview(url, null, null);
            }
        } catch (IOException | IllegalArgumentException failure) {
            throw new BizException(ErrorCode.MARKET_UNAVAILABLE);
        }
    }

    private static boolean configured(MarketProperties.Partner partner) {
        return partner != null && partner.enabled();
    }
}
