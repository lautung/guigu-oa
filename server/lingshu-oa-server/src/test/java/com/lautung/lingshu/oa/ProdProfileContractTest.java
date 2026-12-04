package com.lautung.lingshu.oa;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.yaml.snakeyaml.Yaml;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.LinkedHashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 生产 profile 的可交付性（#313）：prod 不加载 dev，因此 dev 里的弱默认值、本地地址与
 * 「运行期必需但与环境无关」的装配项都必须在这里独立成立，否则生产容器会带着演示默认值、
 * 扫不到 mapper XML 或用 ISO 时间格式启动。
 *
 * <p>这里只断言打包进 jar 的 YAML（真正生效的配置），编排层「缺变量即失败」由
 * {@code scripts/check-env-template.mjs} 与 {@code docker compose config} 守卫。</p>
 */
class ProdProfileContractTest {

    private final Map<String, Object> base = load("application.yml");
    private final Map<String, Object> prod = load("application-prod.yml");

    @Test
    void saTokenEnforcesHeaderOnlyNonSharedTwoHourTokens() {
        Map<String, Object> saToken = nested(base, "sa-token");
        assertEquals("token", saToken.get("token-name"));
        assertEquals(false, saToken.get("is-read-cookie"));
        assertEquals(false, saToken.get("is-read-body"));
        assertEquals(true, saToken.get("is-read-header"));
        assertEquals(false, saToken.get("is-share"));
        assertEquals(7200, ((Number) saToken.get("timeout")).intValue());
    }

    @Test
    void attachmentStorageRequiresEveryCredential() {
        Map<String, Object> attachments = nested(nested(prod, "lingshu"), "oa");
        Map<String, Object> storage = nested(attachments, "attachments");

        for (String key : new String[]{"endpoint", "public-endpoint", "bucket", "access-key", "secret-key"}) {
            String value = String.valueOf(storage.get(key));
            assertTrue(value.startsWith("${S3_") && value.endsWith("}") && !value.contains(":"),
                    "prod 的 " + key + " 必须是无默认值的环境变量占位：" + value);
        }
        assertEquals("${S3_REGION:us-east-1}", storage.get("region"), "区域可以有中性默认值");
    }

    @Test
    void runtimeWiringMissingFromDevIsPresent() {
        Map<String, Object> mybatis = nested(prod, "mybatis-plus");
        assertEquals("classpath*:com/lautung/lingshu/oa/*/mapper/xml/*.xml",
                mybatis.get("mapper-locations"), "prod 必须自己给 mapper XML 定位（#312 包名迁移后）");

        Map<String, Object> jackson = nested(nested(prod, "spring"), "jackson");
        assertEquals("yyyy-MM-dd HH:mm:ss", jackson.get("date-format"));
        assertEquals("GMT+8", jackson.get("time-zone"));

        Map<String, Object> flowable = nested(prod, "flowable");
        assertEquals("${FLOWABLE_DATABASE_SCHEMA_UPDATE:true}", flowable.get("database-schema-update"));
        assertEquals("full", flowable.get("history-level"));
    }

    @Test
    void attachmentTuningKnobsAreDeclaredInProd() {
        // prod 不加载 dev：只有这里声明了，.env.example 里的这些变量在生产才会真正绑定。
        Map<String, Object> storage = nested(nested(nested(prod, "lingshu"), "oa"), "attachments");
        for (String key : new String[]{
                "upload-url-ttl", "download-url-ttl", "pending-ttl", "cleanup-interval", "max-file-size-bytes"}) {
            String value = String.valueOf(storage.get(key));
            assertTrue(value.startsWith("${") && value.endsWith("}"),
                    "prod 必须声明 attachments." + key + "（否则生产改该环境变量静默无效）：" + value);
        }
    }

    @Test
    void interfaceDocsStayClosed() {
        Map<String, Object> springdoc = nested(prod, "springdoc");
        assertEquals(false, nested(springdoc, "api-docs").get("enabled"));
        assertEquals(false, nested(springdoc, "swagger-ui").get("enabled"));
    }

    private Map<String, Object> load(String resource) {
        try (InputStream input = new ClassPathResource(resource).getInputStream()) {
            Map<String, Object> loaded = new Yaml().load(input);
            return loaded == null ? Map.of() : loaded;
        } catch (IOException exception) {
            throw new UncheckedIOException("读取配置失败：" + resource, exception);
        }
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> nested(Map<String, Object> config, String key) {
        Object value = config.get(key);
        return value instanceof Map ? (Map<String, Object>) value : new LinkedHashMap<>();
    }
}
