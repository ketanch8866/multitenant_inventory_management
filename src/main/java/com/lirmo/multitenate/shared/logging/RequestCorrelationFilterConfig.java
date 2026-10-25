package com.lirmo.multitenate.shared.logging;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;

@Configuration
public class RequestCorrelationFilterConfig {

  @Bean
  public FilterRegistrationBean<RequestCorrelationFilter> requestCorrelationFilterRegistration() {
    final FilterRegistrationBean<RequestCorrelationFilter> registration = new FilterRegistrationBean<>();
    registration.setFilter(new RequestCorrelationFilter());
    registration.addUrlPatterns("/*");
    registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
    return registration;
  }
}