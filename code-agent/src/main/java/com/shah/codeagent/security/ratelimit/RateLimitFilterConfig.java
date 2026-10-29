
package com.shah.codeagent.security.ratelimit;

import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class RateLimitFilterConfig {

    @Bean
    public RateLimitFilter rateLimitFilter(
            RateLimitProperties properties) {
        return new RateLimitFilter(properties);
    }

    @Bean
    public FilterRegistrationBean<RateLimitFilter>
    rateLimitFilterServletRegistration(RateLimitFilter rateLimitFilter) {

        FilterRegistrationBean<RateLimitFilter> registration =
                new FilterRegistrationBean<>(rateLimitFilter);

        // Spring Security will execute the filter instead.
        registration.setEnabled(false);
        return registration;
    }
}
