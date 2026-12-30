package com.im.platform.server.config;

import com.im.platform.framework.config.InternalProperties;

import org.apache.catalina.connector.Connector;
import org.springframework.boot.web.embedded.tomcat.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 为内嵌 Tomcat 追加 Internal 接口的监听连接器。
 */
@Configuration(proxyBeanMethods = false)
public class InternalConnectorConfig {

    @Bean
    public WebServerFactoryCustomizer<TomcatServletWebServerFactory> internalConnectorCustomizer(
            InternalProperties properties) {
        return factory -> factory.addAdditionalTomcatConnectors(createConnector(properties.getPort()));
    }

    private static Connector createConnector(int port) {
        Connector connector = new Connector("org.apache.coyote.http11.Http11NioProtocol");
        connector.setScheme("http");
        connector.setPort(port);
        return connector;
    }
}
