package com.lautung.lingshu.oa.auth;

import com.lautung.lingshu.oa.framework.config.springdoc.SpringDocConfig;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

public class OpenApiContractTest {

    @Test
    public void knife4jDocketConfigMustStayAbsent() {
        assertNull(load("com.lautung.lingshu.oa.framework.config.knife4j.Knife4jConfig"));
    }

    @Test
    public void springdocMetadataUsesTheProductBrand() {
        OpenAPI api = new SpringDocConfig().openAPI();

        assertEquals("灵枢办公 API", api.getInfo().getTitle());
        assertEquals("灵枢办公（Lingshu OA）统一客户端办事 / 配置合同面", api.getInfo().getDescription());
    }

    @Test
    public void springdocConfigExposesTokenHeader() {
        OpenAPI api = new SpringDocConfig().openAPI();
        SecurityScheme token = api.getComponents().getSecuritySchemes().get("token");
        assertNotNull(token);
        assertEquals(SecurityScheme.Type.APIKEY, token.getType());
        assertEquals(SecurityScheme.In.HEADER, token.getIn());
        assertEquals("token", token.getName());
    }

    private Class<?> load(String className) {
        try {
            return Class.forName(className);
        } catch (ClassNotFoundException exception) {
            return null;
        }
    }
}
