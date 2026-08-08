package com.lirmo.multitenate.shared.advices;


import com.lirmo.multitenate.shared.response.ApiError;
import com.lirmo.multitenate.shared.response.ApiResponse;
import jakarta.annotation.Nullable;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

import java.util.List;

@RestControllerAdvice

public class GlobalResponseHandler implements ResponseBodyAdvice<Object> {
  private static final List<String> PASSTHROUGH_PREFIXES = List.of("/v3/api-docs", "/swagger-ui", "/actuator");

  @Override
  @Nullable
  public Object beforeBodyWrite(@Nullable final Object body,
                                @SuppressWarnings("null") final MethodParameter returnType,
                                @SuppressWarnings("null") final MediaType selectedContentType,
                                @SuppressWarnings("null") final Class<? extends HttpMessageConverter<?>> converterType,
                                @SuppressWarnings("null") final ServerHttpRequest request,
                                @SuppressWarnings("null") final ServerHttpResponse response) {

    final String path = request.getURI().getPath();
    if (PASSTHROUGH_PREFIXES.stream().anyMatch(path::startsWith)) {
      return body;
    }
    if (body instanceof ApiResponse<?>) {
      return body;
    }

    if (body instanceof ApiError apiError) {
      return ApiResponse.error(apiError);
    }
    return ApiResponse.ok(body);
  }

  @Override
  public boolean supports(@SuppressWarnings("null") MethodParameter returnType,
                          @SuppressWarnings("null") Class<? extends HttpMessageConverter<?>> converterType) {
    return true;
  }

}
