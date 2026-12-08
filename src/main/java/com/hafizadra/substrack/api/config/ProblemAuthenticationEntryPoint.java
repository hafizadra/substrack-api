package com.hafizadra.substrack.api.config;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerExceptionResolver;

import com.hafizadra.substrack.api.common.UnauthorizedException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Menjawab 401 untuk permintaan yang butuh login tetapi tanpa token yang sah.
 *
 * <p>Filter Spring Security berjalan sebelum controller, jadi @RestControllerAdvice
 * biasanya tidak ikut. Di sini kesalahannya diteruskan ke HandlerExceptionResolver
 * milik Spring MVC, sehingga GlobalExceptionHandler yang menulis body-nya dan
 * formatnya persis sama dengan error lain (ProblemDetail + code).
 */
@Component
public class ProblemAuthenticationEntryPoint implements AuthenticationEntryPoint {

    private final HandlerExceptionResolver resolver;

    public ProblemAuthenticationEntryPoint(@Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver) {
        this.resolver = resolver;
    }

    @Override
    public void commence(HttpServletRequest request, HttpServletResponse response,
            AuthenticationException authException) {
        // Header WWW-Authenticate dipasang oleh GlobalExceptionHandler.
        resolver.resolveException(request, response, null, new UnauthorizedException());
    }
}
