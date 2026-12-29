package ma.municity.tax.controller;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.ViewControllerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class TaxUiConfig implements WebMvcConfigurer {

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/api/v1/taxes/ui/**")
                .addResourceLocations("classpath:/static/taxes/");
    }

    @Override
    public void addViewControllers(ViewControllerRegistry registry) {
        registry.addViewController("/api/v1/taxes/ui").setViewName("forward:/api/v1/taxes/ui/index.html");
        registry.addViewController("/api/v1/taxes/ui/").setViewName("forward:/api/v1/taxes/ui/index.html");
    }
}

