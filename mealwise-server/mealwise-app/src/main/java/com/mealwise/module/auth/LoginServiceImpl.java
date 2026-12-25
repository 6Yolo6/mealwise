package com.mealwise.module.auth;

import com.mealwise.module.user.AccountMapper;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.time.Clock;
import java.time.Duration;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(rollbackFor = Exception.class)
public class LoginServiceImpl implements LoginService {
    private final Clock clock;
    private final NimbusJwtEncoder encoder;
    private final AccountMapper accounts;

    public LoginServiceImpl(Clock clock, SecretKey key, AccountMapper accounts) {
        this.clock = clock;
        this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        this.accounts = accounts;
    }

    @Override
    public LoginResult wechat(String openid) {
        boolean created = accounts.register(openid) == 1;
        return issue(accounts.findByOpenid(openid), created);
    }

    @Override
    public LoginResult development() {
        return issue(1L, false);
    }

    private LoginResult issue(Long userId, boolean created) {
        if (!created) {
            accounts.recordLogin(userId);
        }
        var now = clock.instant();
        var claims = JwtClaimsSet.builder().issuer("mealwise").subject(userId.toString()).id(UUID.randomUUID().toString())
                .issuedAt(now).expiresAt(now.plus(Duration.ofHours(8))).build();
        var parameters = JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims);
        return new LoginResult(encoder.encode(parameters).getTokenValue(), userId, created);
    }
}
