package com.lirmo.multitenate.shared.advices;


import com.lirmo.multitenate.shared.response.ApiError;
import com.lirmo.multitenate.shared.response.ApiMessage;
import com.lirmo.multitenate.shared.response.ApiResponse;
import jakarta.annotation.Nullable;
import org.springframework.core.MethodParameter;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

import java.util.List;
import java.util.Set;

@RestControllerAdvice
public class GlobalResponseHandler implements ResponseBodyAdvice<Object> {

  private static final List<String> ALLOWED_ROUTES = List.of("/v3/api-docs", "/actuator");
  private static final Set<Integer> NO_BODY_STATUSES =
      Set.of(HttpStatus.NO_CONTENT.value(), HttpStatus.RESET_CONTENT.value());

  @Override
  @Nullable
  public Object beforeBodyWrite(@Nullable final Object body, @SuppressWarnings("null") final MethodParameter returnType,
                                @SuppressWarnings("null") final MediaType selectedContentType,
                                @SuppressWarnings("null") final Class<? extends HttpMessageConverter<?>> converterType,
                                @SuppressWarnings("null") final ServerHttpRequest request,
                                @SuppressWarnings("null") final ServerHttpResponse response) {

    final boolean isAllowedRoute = ALLOWED_ROUTES.stream()
        .anyMatch(route -> request.getURI().getPath().contains(route));
    if (isAllowedRoute) {
      return body;
    }

    final int actualStatus = resolveStatus(response);
    if (body == null || NO_BODY_STATUSES.contains(actualStatus)) {
      return null;
    }

    if (body instanceof ApiResponse<?>) {
      return body;
    }

    if (body instanceof ApiError apiError) {
      return ApiResponse.error(apiError);
    }

    return ApiResponse.ok(HttpStatus.valueOf(actualStatus),
        resolveMessage(returnType, request.getMethod(), actualStatus), body);
  }

  @Override
  public boolean supports(@SuppressWarnings("null") final MethodParameter returnType,
                          @SuppressWarnings("null") final Class<? extends HttpMessageConverter<?>> converterType) {
    return true;
  }

  private int resolveStatus(final ServerHttpResponse response) {
    if (response instanceof ServletServerHttpResponse servletResponse) {
      return servletResponse.getServletResponse().getStatus();
    }
    return HttpStatus.OK.value();
  }

  private String resolveMessage(final MethodParameter returnType, final HttpMethod method, final int status) {
    final ApiMessage explicit = returnType.getMethodAnnotation(ApiMessage.class);
    if (explicit != null) {
      return explicit.value();
    }
    return defaultMessageFor(method, status);
  }

  private String defaultMessageFor(final HttpMethod method, final int status) {
    if (status == HttpStatus.CREATED.value()) {
      return "Resource created successfully.";
    }
    if (HttpMethod.GET.equals(method)) {
      return "Resource retrieved successfully.";
    }
    if (HttpMethod.PUT.equals(method) || HttpMethod.PATCH.equals(method)) {
      return "Resource updated successfully.";
    }
    if (HttpMethod.DELETE.equals(method)) {
      return "Resource deleted successfully.";
    }
    return "Request completed successfully.";
  }
}
