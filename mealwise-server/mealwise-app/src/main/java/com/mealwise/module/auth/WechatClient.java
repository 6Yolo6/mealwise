package com.mealwise.module.auth;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mealwise.common.exception.BizException;
import com.mealwise.common.result.ErrorCode;
import java.net.http.HttpClient;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

@Component
public class WechatClient {
    private final WechatSettings settings;
    private final Clock clock;
    private final ObjectMapper json;
    private final RestClient client;
    private String accessToken;
    private Instant refreshAt = Instant.EPOCH;

    @Autowired
    public WechatClient(WechatSettings settings, Clock clock, ObjectMapper json) {
        this(settings, clock, json, newClient());
    }

    WechatClient(WechatSettings settings, Clock clock, ObjectMapper json, RestClient client) {
        this.settings = settings;
        this.clock = clock;
        this.json = json;
        this.client = client;
    }

    private static RestClient newClient() {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(3)).build());
        factory.setReadTimeout(Duration.ofSeconds(5));
        return RestClient.builder().baseUrl("https://api.weixin.qq.com").requestFactory(factory).build();
    }

    public String exchange(String code) {
        if (!settings.loginConfigured()) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "微信登录尚未配置，请联系管理员");
        }
        var response = call(client.get().uri("/sns/jscode2session?appid={appId}&secret={secret}&js_code={code}&grant_type=authorization_code",
                settings.appId(), settings.appSecret(), code));
        int error = response.path("errcode").asInt();
        if (error == 40029 || error == 40163) {
            throw new BizException(ErrorCode.INVALID_PARAM, "微信登录凭证已失效，请重试");
        }
        String openid = response.path("openid").asText("");
        if (error != 0 || !openid.matches("[A-Za-z0-9_-]{1,64}")) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "微信登录失败，请稍后再试");
        }
        return openid;
    }

    public int sendReminder(String openid, String summary, String advice) {
        if (!settings.reminderConfigured()) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "微信订阅消息尚未配置");
        }
        var data = Map.of(settings.itemField(), field(summary), settings.adviceField(), field(advice));
        var payload = Map.of("touser", openid, "template_id", settings.templateId(), "page", "pages/recommend/index", "data", data);
        int result = send(payload, token(false));
        return result == 40014 || result == 42001 ? send(payload, token(true)) : result;
    }

    private Map<String, String> field(String value) {
        return Map.of("value", value.codePointCount(0, value.length()) <= 20 ? value
                : value.substring(0, value.offsetByCodePoints(0, 19)) + "…");
    }

    private int send(Map<String, ?> payload, String token) {
        return call(client.post().uri("/cgi-bin/message/subscribe/send?access_token={token}", token)
                .contentType(MediaType.APPLICATION_JSON).body(payload)).path("errcode").asInt(-1);
    }

    private synchronized String token(boolean refresh) {
        if (!refresh && clock.instant().isBefore(refreshAt)) {
            return accessToken;
        }
        var response = call(client.post().uri("/cgi-bin/stable_token").contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("appid", settings.appId(), "secret", settings.appSecret(),
                        "grant_type", "client_credential", "force_refresh", refresh)));
        String token = response.path("access_token").asText("");
        if (token.isBlank()) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "微信订阅服务暂不可用");
        }
        accessToken = token;
        refreshAt = clock.instant().plusSeconds(Math.max(0, response.path("expires_in").asLong() - 120));
        return accessToken;
    }

    private JsonNode call(RestClient.RequestHeadersSpec<?> request) {
        try {
            String body = request.retrieve().body(String.class);
            if (body != null) {
                var result = json.readTree(body);
                if (result.isObject()) {
                    return result;
                }
            }
        } catch (RestClientException | JsonProcessingException failure) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "微信服务连接失败，请稍后重试");
        }
        throw new BizException(ErrorCode.INTERNAL_ERROR, "微信服务暂时不可用");
    }
}
