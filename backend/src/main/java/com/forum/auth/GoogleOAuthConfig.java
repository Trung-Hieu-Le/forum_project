package com.forum.auth;

import com.forum.shared.config.AppProperties;

import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.oauth2.client.CommonOAuth2Provider;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;
import org.springframework.security.oauth2.client.registration.InMemoryClientRegistrationRepository;

/**
 * Registers Google only when both credentials are present; without them there is no OAuth2 login at all
 * (Spring Boot's own properties-based registration would fail on a blank client id).
 * Spring Security then handles state, nonce, PKCE and ID-token validation for the authorization-code flow.
 * Redirect URI: {@code {app.frontend-url}/login/oauth2/code/google}.
 */
@Configuration
// ConditionalOnProperty would treat an empty value (GOOGLE_CLIENT_ID=) as "present", hence the expression.
@ConditionalOnExpression("!'${app.google.client-id:}'.isBlank() and !'${app.google.client-secret:}'.isBlank()")
class GoogleOAuthConfig {

    @Bean
    public ClientRegistrationRepository clientRegistrationRepository(AppProperties properties) {
        AppProperties.Google google = properties.google();
        ClientRegistration registration = CommonOAuth2Provider.GOOGLE.getBuilder("google")
            .clientId(google.clientId())
            .clientSecret(google.clientSecret())
            .scope("openid", "email", "profile")
            // Fixed from app.frontend-url instead of the {baseUrl} template: behind nginx Tomcat rewrites the
            // request port from X-Forwarded-Proto and drops ":8888", which Google rejects (redirect_uri_mismatch).
            .redirectUri(properties.frontendUrl().replaceAll("/+$", "") + "/login/oauth2/code/google")
            // Spring enables PKCE by itself only for public clients; this client has a secret, so ask for it.
            .clientSettings(ClientRegistration.ClientSettings.builder().requireProofKey(true).build())
            .build();
        return new InMemoryClientRegistrationRepository(registration);
    }
}
