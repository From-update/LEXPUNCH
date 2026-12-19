package com.lexiontech.lexpunch.config;

import com.lexiontech.lexpunch.security.PageAccessInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebMvcConfig implements WebMvcConfigurer {

    private final PageAccessInterceptor pageAccessInterceptor;

    public WebMvcConfig(PageAccessInterceptor pageAccessInterceptor) {
        this.pageAccessInterceptor = pageAccessInterceptor;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(pageAccessInterceptor)
            .addPathPatterns("/api/v1/**");
    }
}
