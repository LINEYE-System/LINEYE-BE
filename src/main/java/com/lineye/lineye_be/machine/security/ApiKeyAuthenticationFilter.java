package com.lineye.lineye_be.machine.security;

import com.lineye.lineye_be.global.error.BusinessException;
import com.lineye.lineye_be.machine.service.ApiKeyService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

import java.io.IOException;
import java.util.List;

public class ApiKeyAuthenticationFilter extends OncePerRequestFilter {

    private final ApiKeyService apiKeyService;
    private final HandlerExceptionResolver resolver;

    public ApiKeyAuthenticationFilter(
            ApiKeyService apiKeyService,
            HandlerExceptionResolver resolver
    ) {
        this.apiKeyService = apiKeyService;
        this.resolver = resolver;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String apiKey = request.getHeader("X-API-Key");

        String machineId;

        try {
            machineId = apiKeyService.authenticate(apiKey);

            if ("GET".equals(request.getMethod())
                    && "/api/v1/ingest/commands".equals(request.getServletPath())) {

                String[] requestedMachineIds =
                        request.getParameterValues("machineId");

                if (requestedMachineIds == null || requestedMachineIds.length != 1) {
                    throw BusinessException.invalidField(
                            "machineId",
                            "설비 ID를 하나 지정해야 합니다."
                    );
                }

                apiKeyService.validateMachineAccess(
                        machineId,
                        requestedMachineIds[0]
                );
            }
        } catch (RuntimeException e) {
            SecurityContextHolder.clearContext();
            resolver.resolveException(request, response, null, e);
            return;
        }
        UsernamePasswordAuthenticationToken authentication =
                UsernamePasswordAuthenticationToken.authenticated(
                        machineId,
                        null,
                        List.of(new SimpleGrantedAuthority("ROLE_MACHINE"))
                );

        SecurityContext context = SecurityContextHolder.createEmptyContext();
        context.setAuthentication(authentication);
        SecurityContextHolder.setContext(context);

        filterChain.doFilter(request, response);
    }
}
