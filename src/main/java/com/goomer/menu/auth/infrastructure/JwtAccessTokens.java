package com.goomer.menu.auth.infrastructure;

import com.goomer.menu.auth.application.AuthPorts.AccessTokens;
import com.goomer.menu.auth.application.AuthPorts.AuthContext;
import com.goomer.menu.shared.application.UnauthenticatedException;
import com.goomer.menu.shared.domain.Clock;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

/**
 * JWT HS256 com validade de 1 hora (Nimbus, pelo Spring Security): {@code sub} é o id do usuário,
 * {@code rid} o do restaurante e {@code email} o e-mail (para o log). A emissão e a verificação
 * usam o mesmo {@link Clock}, então os testes controlam o vencimento. O mesmo decoder serve ao
 * resource server do Spring Security, que guarda as rotas protegidas.
 */
public final class JwtAccessTokens implements AccessTokens {
  private static final int MIN_SECRET_LENGTH = 32;

  private final JwtEncoder encoder;
  private final NimbusJwtDecoder decoder;
  private final Clock clock;

  public JwtAccessTokens(String secret, Clock clock) {
    if (secret == null || secret.length() < MIN_SECRET_LENGTH) {
      throw new IllegalArgumentException("JWT_SECRET precisa ter pelo menos 32 caracteres.");
    }
    SecretKey key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    this.clock = clock;
    this.encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
    this.decoder = NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
    JwtTimestampValidator timestamps = new JwtTimestampValidator(Duration.ZERO);
    timestamps.setClock(new ClockAdapter(clock));
    decoder.setJwtValidator(
        new DelegatingOAuth2TokenValidator<>(List.of(timestamps, JwtAccessTokens::claims)));
  }

  @Override
  public String issue(long userId, long restaurantId, String email) {
    Instant now = clock.now().truncatedTo(ChronoUnit.SECONDS);
    JwtClaimsSet claims =
        JwtClaimsSet.builder()
            .subject(String.valueOf(userId))
            .issuedAt(now)
            .expiresAt(now.plusSeconds(TTL_SECONDS))
            .claim(CLAIM_RESTAURANT, restaurantId)
            .claim(CLAIM_EMAIL, email)
            .build();
    JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
    return encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
  }

  @Override
  public AuthContext verify(String token) {
    try {
      return contextOf(decoder.decode(token));
    } catch (JwtException invalid) {
      throw new UnauthenticatedException("Token inválido ou vencido.");
    }
  }

  /** O decoder do resource server (assinatura, vencimento e claims obrigatórias). */
  public JwtDecoder decoder() {
    return decoder;
  }

  /** Converte o JWT já validado na autenticação do Spring Security, com o AuthContext dentro. */
  public AbstractAuthenticationToken authenticate(Jwt jwt) {
    return new Authenticated(contextOf(jwt), jwt);
  }

  private static AuthContext contextOf(Jwt jwt) {
    return new AuthContext(
        Long.parseLong(jwt.getSubject()),
        ((Number) jwt.getClaims().get(CLAIM_RESTAURANT)).longValue(),
        (String) jwt.getClaims().get(CLAIM_EMAIL));
  }

  private static OAuth2TokenValidatorResult claims(Jwt jwt) {
    boolean valid =
        jwt.getExpiresAt() != null
            && jwt.getSubject() != null
            && jwt.getSubject().matches("\\d{1,18}")
            && jwt.getClaims().get(CLAIM_RESTAURANT) instanceof Number
            && jwt.getClaims().get(CLAIM_EMAIL) instanceof String;
    return valid
        ? OAuth2TokenValidatorResult.success()
        : OAuth2TokenValidatorResult.failure(
            new OAuth2Error("invalid_token", "Token sem usuário, restaurante ou e-mail.", null));
  }

  /** Autenticação de uma requisição: o principal é o {@link AuthContext}. */
  private static final class Authenticated extends AbstractAuthenticationToken {
    private static final long serialVersionUID = 1L;

    private final AuthContext context;
    private final transient Jwt jwt;

    Authenticated(AuthContext context, Jwt jwt) {
      super(List.of());
      this.context = context;
      this.jwt = jwt;
      setAuthenticated(true);
    }

    @Override
    public Object getPrincipal() {
      return context;
    }

    @Override
    public Object getCredentials() {
      return jwt.getTokenValue();
    }
  }

  /** O {@code java.time.Clock} que o validador do Spring pede, lendo o relógio da aplicação. */
  private static final class ClockAdapter extends java.time.Clock {
    private final Clock clock;

    ClockAdapter(Clock clock) {
      this.clock = clock;
    }

    @Override
    public ZoneId getZone() {
      return ZoneOffset.UTC;
    }

    @Override
    public java.time.Clock withZone(ZoneId zone) {
      return this;
    }

    @Override
    public Instant instant() {
      return clock.now();
    }
  }
}
