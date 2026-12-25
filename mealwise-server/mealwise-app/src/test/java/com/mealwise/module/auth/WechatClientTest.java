package com.mealwise.module.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mealwise.common.exception.BizException;
import java.time.Clock;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class WechatClientTest {
    private static final String ROOT = "https://wechat.invalid";
    private final RestClient.Builder builder = RestClient.builder().baseUrl(ROOT);
    private final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
    private final WechatSettings settings = new WechatSettings("app", "test-only", "template", "thing3", "thing5");
    private final WechatClient client = new WechatClient(settings, Clock.systemUTC(), new ObjectMapper(), builder.build());

    @AfterEach
    void verify() {
        server.verify();
    }

    @Test
    void exchangesOneTimeCodeAndRejectsReusedCode() {
        String url = ROOT + "/sns/jscode2session?appid=app&secret=" + settings.appSecret() + "&js_code=temporary&grant_type=authorization_code";
        server.expect(requestTo(url)).andExpect(method(HttpMethod.GET))
                .andRespond(withSuccess("{\"openid\":\"wx_account\",\"session_key\":\"private\"}", MediaType.TEXT_PLAIN));
        server.expect(requestTo(url)).andRespond(withSuccess("{\"errcode\":40163}", MediaType.APPLICATION_JSON));
        assertThat(client.exchange("temporary")).isEqualTo("wx_account");
        assertThatThrownBy(() -> client.exchange("temporary")).isInstanceOf(BizException.class).hasMessageContaining("失效");
    }

    @Test
    void refusesUnconfiguredWechatWithoutContactingProvider() {
        var absent = new WechatSettings("", "", "", "thing1", "thing2");
        var disabled = new WechatClient(absent, Clock.systemUTC(), new ObjectMapper(), builder.build());
        assertThatThrownBy(() -> disabled.exchange("code")).isInstanceOf(BizException.class).hasMessageContaining("尚未配置");
        assertThatThrownBy(() -> disabled.sendReminder("wx", "测试", "测试")).isInstanceOf(BizException.class).hasMessageContaining("尚未配置");
        assertThat(settings.toString()).doesNotContain(settings.appSecret());
    }

    @Test
    void refreshesInvalidAccessTokenOnceAndReusesReplacement() {
        expectToken(false, "first");
        expectReminder("first", 42001);
        expectToken(true, "second");
        expectReminder("second", 0);
        expectReminder("second", 43101);
        assertThat(client.sendReminder("wx_account", "西红柿", "今晚做汤")).isZero();
        assertThat(client.sendReminder("wx_account", "西红柿", "今晚做汤")).isEqualTo(43101);
    }

    private void expectToken(boolean refresh, String token) {
        server.expect(requestTo(ROOT + "/cgi-bin/stable_token")).andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.force_refresh").value(refresh)).andExpect(jsonPath("$.appid").value("app"))
                .andRespond(withSuccess("{\"access_token\":\"" + token + "\",\"expires_in\":7200}", MediaType.APPLICATION_JSON));
    }

    private void expectReminder(String token, int result) {
        server.expect(requestTo(ROOT + "/cgi-bin/message/subscribe/send?access_token=" + token))
                .andExpect(method(HttpMethod.POST)).andExpect(jsonPath("$.touser").value("wx_account"))
                .andExpect(jsonPath("$.template_id").value("template")).andExpect(jsonPath("$.page").value("pages/recommend/index"))
                .andExpect(jsonPath("$.data.thing3.value").value("西红柿")).andExpect(jsonPath("$.data.thing5.value").value("今晚做汤"))
                .andRespond(withSuccess("{\"errcode\":" + result + "}", MediaType.APPLICATION_JSON));
    }
}
