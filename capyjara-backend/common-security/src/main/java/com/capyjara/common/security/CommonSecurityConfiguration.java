package com.capyjara.common.security;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration(proxyBeanMethods = false)
public class CommonSecurityConfiguration implements WebMvcConfigurer {
    private final CurrentLoginUserProvider provider;

    public CommonSecurityConfiguration(CurrentLoginUserProvider provider) {
        this.provider = provider;
    }

    @Bean
    static CurrentLoginUserProvider currentLoginUserProvider() {
        return new CurrentLoginUserProvider();
    }

    @Override
    public void addArgumentResolvers(java.util.List<HandlerMethodArgumentResolver> resolvers) {
        resolvers.add(new CurrentLoginUserArgumentResolver(provider));
    }
}
