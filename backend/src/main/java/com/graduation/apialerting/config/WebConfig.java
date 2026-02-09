package com.graduation.apialerting.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

import java.io.IOException;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/**")
                .allowedOriginPatterns("*")
                .allowedMethods("*")
                .allowedHeaders("*");
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/**")
                .addResourceLocations("classpath:/static/")
                .resourceChain(true)
                .addResolver(new PathResourceResolver() {
                    @Override
                    protected Resource getResource(String resourcePath, Resource location) throws IOException {
                        if (resourcePath == null || resourcePath.isBlank() || "/".equals(resourcePath)) {
                            Resource index = location.createRelative("index.html");
                            return (index.exists() && index.isReadable()) ? index : null;
                        }

                        Resource requestedResource = location.createRelative(resourcePath);
                        if (requestedResource.exists() && requestedResource.isReadable()) {
                            return requestedResource;
                        }

                        if (resourcePath.endsWith("/")) {
                            Resource index = location.createRelative(resourcePath + "index.html");
                            if (index.exists() && index.isReadable()) {
                                return index;
                            }
                        }

                        if (!resourcePath.contains(".")) {
                            Resource index = location.createRelative(resourcePath + "/index.html");
                            if (index.exists() && index.isReadable()) {
                                return index;
                            }
                        }

                        return null;
                    }
                });
    }
}
