package ma.municity.payment.controller;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class PaymentUiConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/api/v1/payments/ui/**")
                .addResourceLocations("classpath:/static/payments/");
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/api/v1/payments/ui").setViewName("forward:/api/v1/payments/ui/index.html");
        registry.addViewController("/api/v1/payments/ui/").setViewName("forward:/api/v1/payments/ui/index.html");
    }
}

