package com.workorder.infra;

import java.io.IOException;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.resource.PathResourceResolver;

/**
 * 单镜像部署用：前端构建产物放在 classpath:/static/，未命中的前端路由统一回落到 index.html。
 *
 * <p>只在 jar 里真的带了 index.html 时才生效，本地纯后端开发（没有前端产物）仍然返回 404，
 * 不会把 /api、/actuator、/swagger-ui 这些后端路径吞掉。
 */
@Configuration
public class SpaFallbackConfig implements WebMvcConfigurer {

    private static final String[] BACKEND_PREFIXES = {"api/", "actuator/", "v3/api-docs", "swagger-ui"};

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/**")
                .addResourceLocations("classpath:/static/")
                .resourceChain(true)
                .addResolver(new PathResourceResolver() {
                    @Override
                    protected Resource getResource(String resourcePath, Resource location) throws IOException {
                        Resource requested = location.createRelative(resourcePath);
                        if (requested.exists() && requested.isReadable()) {
                            return requested;
                        }
                        return indexHtmlFallback(resourcePath);
                    }
                });
    }

    private Resource indexHtmlFallback(String resourcePath) throws IOException {
        for (String prefix : BACKEND_PREFIXES) {
            if (resourcePath.startsWith(prefix)) {
                return null;
            }
        }
        ClassPathResource index = new ClassPathResource("static/index.html");
        return index.exists() ? index : null;
    }
}
