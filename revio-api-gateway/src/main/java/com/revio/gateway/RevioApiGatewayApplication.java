package com.revio.gateway;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * The single public entry point. It applies the SAME security configuration as every service
 * (com.revio.common.security), so a request is authenticated at the edge and again inside each
 * service: a service never trusts the network, only a verified JWT.
 */
@SpringBootApplication(scanBasePackages = { "com.revio.gateway", "com.revio.common" })
public class RevioApiGatewayApplication {

    public static void main(String[] args) {
        SpringApplication.run(RevioApiGatewayApplication.class, args);
    }
}
