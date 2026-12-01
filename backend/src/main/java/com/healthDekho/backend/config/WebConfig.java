package com.healthDekho.backend.config;

import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

import java.io.IOException;

/**
 * Serves the React build packed into the jar (classpath:/static, see the bundle-frontend Maven profile).
 * React Router owns page URLs such as /dashboard or /payments, so a path that is not a file gets index.html.
 * API paths and missing files (anything with an extension) stay 404 instead of returning the page.
 */
@Configuration
public class WebConfig implements WebMvcConfigurer {

    private static final String STATIC_LOCATION = "classpath:/static/";
    private static final Resource INDEX_HTML = new ClassPathResource("static/index.html");

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/**")
                .addResourceLocations(STATIC_LOCATION)
                .resourceChain(true)
                .addResolver(new SinglePageAppResolver());
    }

    static class SinglePageAppResolver extends PathResourceResolver {

        @Override
        protected Resource getResource(String resourcePath, Resource location) throws IOException {
            Resource file = super.getResource(resourcePath, location);
            if (file != null) {
                return file;
            }
            boolean pageRoute = !resourcePath.startsWith("api/") && !lastSegment(resourcePath).contains(".");
            return pageRoute && INDEX_HTML.isReadable() ? INDEX_HTML : null;
        }

        private static String lastSegment(String path) {
            return path.substring(path.lastIndexOf('/') + 1);
        }
    }
}
