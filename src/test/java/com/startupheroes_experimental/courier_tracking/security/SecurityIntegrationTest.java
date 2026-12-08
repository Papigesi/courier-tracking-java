package com.startupheroes_experimental.courier_tracking.security;

import com.startupheroes_experimental.courier_tracking.exception.GlobalExceptionHandler;
import com.startupheroes_experimental.courier_tracking.security.config.JwtConfig;
import com.startupheroes_experimental.courier_tracking.security.config.SecurityConfig;
import com.startupheroes_experimental.courier_tracking.security.controller.AuthController;
import com.startupheroes_experimental.courier_tracking.security.dto.LoginRequest;
import com.startupheroes_experimental.courier_tracking.security.handler.SecurityErrorHandler;
import com.startupheroes_experimental.courier_tracking.security.jwt.JwtService;
import com.startupheroes_experimental.courier_tracking.store.controller.StoreController;
import com.startupheroes_experimental.courier_tracking.store.service.StoreService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestComponent;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.json.JsonMapper;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(
        controllers = {AuthController.class, StoreController.class},
        properties = {
                "security.jwt.secret=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
                "security.jwt.issuer=courier-tracking",
                "security.jwt.expiration=900"
        }
)
@Import({SecurityConfig.class, JwtConfig.class, JwtService.class,
        SecurityErrorHandler.class, GlobalExceptionHandler.class,
        SecurityIntegrationTest.TestUsers.class,
        SecurityIntegrationTest.InfrastructureController.class})
class SecurityIntegrationTest {

    private static final String PASSWORD = "test-password";
    private static final String UNAUTHORIZED_MESSAGE =
            "Authentication is required or credentials are invalid";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JsonMapper jsonMapper;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private JwtDecoder jwtDecoder;

    @MockitoSpyBean
    private JwtService jwtService;

    @MockitoBean
    private StoreService storeService;

    @ParameterizedTest
    @ValueSource(strings = {"/actuator/info", "/swagger-ui.html", "/v3/api-docs"})
    void shouldReturnJsonAndBasicChallengeWhenInfrastructureCredentialsAreMissing(String path)
            throws Exception {
        expectError(mockMvc.perform(get(path)), HttpStatus.UNAUTHORIZED, UNAUTHORIZED_MESSAGE)
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE,
                        "Basic realm=\"Courier Tracking\""));
    }

    @ParameterizedTest
    @CsvSource({"admin,wrong-password", "unknown,test-password", "disabled,test-password"})
    void shouldReturnJsonAndBasicChallengeWhenCredentialsAreRejected(String username, String password)
            throws Exception {
        expectError(mockMvc.perform(get("/actuator/info").with(httpBasic(username, password))),
                HttpStatus.UNAUTHORIZED, UNAUTHORIZED_MESSAGE)
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE,
                        "Basic realm=\"Courier Tracking\""));
    }

    @ParameterizedTest
    @ValueSource(strings = {"courier", "monitoring"})
    void shouldReturnJsonForbiddenWhenBasicAccountCannotAccessSwagger(String username)
            throws Exception {
        expectError(mockMvc.perform(get("/v3/api-docs").with(httpBasic(username, PASSWORD))),
                HttpStatus.FORBIDDEN, "Access denied")
                .andExpect(header().doesNotExist(HttpHeaders.WWW_AUTHENTICATE));
    }

    @ParameterizedTest
    @CsvSource({"admin,/actuator/info", "monitoring,/actuator/prometheus"})
    void shouldAllowBasicAccountWithRequiredRole(String username, String path) throws Exception {
        mockMvc.perform(get(path).with(httpBasic(username, PASSWORD)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("UP"));
    }

    @Test
    void shouldAllowHealthCheckWithoutCredentials() throws Exception {
        mockMvc.perform(get("/actuator/health"))
                .andExpect(status().isOk());
    }

    @Test
    void shouldReturnJsonAndBearerChallengeWhenApiCredentialsAreMissing() throws Exception {
        expectError(mockMvc.perform(get("/api/stores")), HttpStatus.UNAUTHORIZED, UNAUTHORIZED_MESSAGE)
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, startsWith("Bearer ")));

        verifyNoInteractions(storeService);
    }

    @Test
    void shouldRejectBasicCredentialsOnBearerApi() throws Exception {
        expectError(mockMvc.perform(get("/api/stores").with(httpBasic("admin", PASSWORD))),
                HttpStatus.UNAUTHORIZED, UNAUTHORIZED_MESSAGE)
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, startsWith("Bearer ")));

        verifyNoInteractions(storeService);
    }

    @ParameterizedTest
    @ValueSource(strings = {"Bearer not-a-jwt", "Bearer invalid token!"})
    void shouldReturnJsonAndInvalidTokenChallengeForMalformedBearerCredentials(String authorization)
            throws Exception {
        expectInvalidToken(authorization);
    }

    @Test
    void shouldRejectExpiredBearerToken() throws Exception {
        expectInvalidToken("Bearer " + signedToken("courier-tracking", Instant.now().minusSeconds(120)));
    }

    @Test
    void shouldRejectBearerTokenFromWrongIssuer() throws Exception {
        expectInvalidToken("Bearer " + signedToken("other-issuer", Instant.now().plusSeconds(900)));
    }

    @Test
    void shouldRejectBearerTokenWithInvalidSignature() throws Exception {
        String token = bearerToken("admin", "ADMIN");
        int signatureStart = token.lastIndexOf('.') + 1;
        char replacement = token.charAt(signatureStart) == 'A' ? 'B' : 'A';
        String tamperedToken = token.substring(0, signatureStart) + replacement
                + token.substring(signatureStart + 1);

        expectInvalidToken("Bearer " + tamperedToken);
    }

    @Test
    void shouldReturnJsonAndInsufficientScopeChallengeWhenBearerRoleIsForbidden() throws Exception {
        expectError(mockMvc.perform(get("/api/stores")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + bearerToken("monitoring", "MONITORING"))),
                HttpStatus.FORBIDDEN, "Access denied")
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, startsWith("Bearer ")))
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE,
                        containsString("error=\"insufficient_scope\"")));

        verifyNoInteractions(storeService);
    }

    @ParameterizedTest
    @CsvSource({
            "admin,wrong-password", "unknown,test-password", "disabled,test-password",
            "locked,test-password", "expired,test-password", "password-expired,test-password"
    })
    void shouldReturnJsonUnauthorizedAndNoTokenWhenLoginFails(String username, String password)
            throws Exception {
        expectError(login(username, password), HttpStatus.UNAUTHORIZED,
                "Invalid credentials or inactive account")
                .andExpect(jsonPath("$.accessToken").doesNotExist());

        verify(jwtService, never()).generateToken(any());
    }

    @Test
    void shouldReturnJsonForbiddenAndNoTokenWhenMonitoringAccountLogsIn() throws Exception {
        expectError(login("monitoring", PASSWORD), HttpStatus.FORBIDDEN, "Access denied")
                .andExpect(jsonPath("$.accessToken").doesNotExist());

        verify(jwtService, never()).generateToken(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"admin", "courier"})
    void shouldIssueUsableBearerTokenWithNoStoreHeaderOnSuccessfulLogin(String username) throws Exception {
        when(storeService.findAll()).thenReturn(List.of());

        String response = login(username, PASSWORD)
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(jsonPath("$.accessToken").isNotEmpty())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresIn").value(900))
                .andReturn().getResponse().getContentAsString();

        String token = jsonMapper.readTree(response).get("accessToken").asString();
        var jwt = jwtDecoder.decode(token);
        assertThat(jwt.getSubject()).isEqualTo(username);
        assertThat(jwt.getClaimAsStringList("roles"))
                .filteredOn(authority -> authority.startsWith("ROLE_"))
                .containsExactly("ROLE_" + username.toUpperCase(java.util.Locale.ROOT));

        mockMvc.perform(get("/api/stores").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(content().json("[]"));

        verify(storeService).findAll();
    }

    @Test
    void shouldRejectBlankLoginFieldsWithoutIssuingToken() throws Exception {
        expectError(login("", ""), HttpStatus.BAD_REQUEST,
                "Validation error has occurred, check field(s)")
                .andExpect(jsonPath("$.validationErrors.username").exists())
                .andExpect(jsonPath("$.validationErrors.password").exists());

        verify(jwtService, never()).generateToken(any());
    }

    private ResultActions login(String username, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(jsonMapper.writeValueAsString(new LoginRequest(username, password))));
    }

    private void expectInvalidToken(String authorization) throws Exception {
        expectError(mockMvc.perform(get("/api/stores").header(HttpHeaders.AUTHORIZATION, authorization)),
                HttpStatus.UNAUTHORIZED, UNAUTHORIZED_MESSAGE)
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE, startsWith("Bearer ")))
                .andExpect(header().string(HttpHeaders.WWW_AUTHENTICATE,
                        containsString("error=\"invalid_token\"")));

        verifyNoInteractions(storeService);
    }

    private ResultActions expectError(ResultActions result, HttpStatus expectedStatus, String message)
            throws Exception {
        return result.andExpect(status().is(expectedStatus.value()))
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
                .andExpect(content().encoding(StandardCharsets.UTF_8))
                .andExpect(jsonPath("$.status").value(expectedStatus.value()))
                .andExpect(jsonPath("$.error").value(expectedStatus.getReasonPhrase()))
                .andExpect(jsonPath("$.message").value(message))
                .andExpect(jsonPath("$.time").isNotEmpty());
    }

    private String bearerToken(String username, String role) {
        return jwtService.generateToken(UsernamePasswordAuthenticationToken.authenticated(
                username, null, AuthorityUtils.createAuthorityList("ROLE_" + role)));
    }

    private String signedToken(String issuer, Instant expiresAt) {
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject("admin")
                .issuedAt(expiresAt.minusSeconds(900))
                .expiresAt(expiresAt)
                .claim("roles", List.of("ROLE_ADMIN"))
                .build();
        return jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestUsers {

        @Bean
        UserDetailsService userDetailsService(PasswordEncoder passwordEncoder) {
            String encodedPassword = passwordEncoder.encode(PASSWORD);
            return new InMemoryUserDetailsManager(
                    User.withUsername("admin").password(encodedPassword).roles("ADMIN").build(),
                    User.withUsername("courier").password(encodedPassword).roles("COURIER").build(),
                    User.withUsername("monitoring").password(encodedPassword).roles("MONITORING").build(),
                    User.withUsername("disabled").password(encodedPassword).roles("COURIER").disabled(true).build(),
                    User.withUsername("locked").password(encodedPassword).roles("COURIER").accountLocked(true).build(),
                    User.withUsername("expired").password(encodedPassword).roles("COURIER").accountExpired(true).build(),
                    User.withUsername("password-expired").password(encodedPassword).roles("COURIER")
                            .credentialsExpired(true).build()
            );
        }
    }

    // Only the infrastructure routes are fixtures; requests use the application's real security chains.
    @TestComponent
    @RestController
    static class InfrastructureController {

        @GetMapping({"/actuator/health", "/actuator/info", "/actuator/prometheus", "/v3/api-docs"})
        Map<String, String> infrastructure() {
            return Map.of("status", "UP");
        }
    }
}
