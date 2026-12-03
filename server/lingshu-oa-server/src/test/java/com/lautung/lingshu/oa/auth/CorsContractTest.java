package com.lautung.lingshu.oa.auth;

import com.lautung.lingshu.oa.common.jwt.JwtHelper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Import;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.http.HttpHeaders;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.CrossOrigin;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.method.HandlerMethod;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

/**
 * 服务端不接跨源（#141，见 ADR 0027）：前端经 nginx 的 {@code /dev-api} 同源代理访问 API，
 * 控制器上的 {@code @CrossOrigin} 或全局跨源配置都会重新打开任意来源与 {@code token} 请求头。
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:lingshu_oa_cors_contract;DB_CLOSE_DELAY=-1;DATABASE_TO_UPPER=FALSE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;INIT=CREATE DOMAIN IF NOT EXISTS DATETIME AS TIMESTAMP")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Sql({"/auth-contract-schema.sql", "/approval-contract-schema.sql"})
@Import(LoginAuthContractTest.InMemoryRedisConfig.class)
class CorsContractTest {

    private static final String HOSTILE_ORIGIN = "http://evil.example";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtHelper jwtHelper;

    @Autowired
    private ApplicationContext applicationContext;

    @Autowired
    @Qualifier("requestMappingHandlerMapping")
    private RequestMappingHandlerMapping handlerMapping;

    @Test
    void approvalReadDoesNotAnswerAHostileOriginWithCorsHeaders() throws Exception {
        mockMvc.perform(get("/admin/process/findPending/1/10")
                        .header("token", adminToken())
                        .header(HttpHeaders.ORIGIN, HOSTILE_ORIGIN))
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS));
    }

    @Test
    void crossOriginPreflightDoesNotGrantTheTokenHeader() throws Exception {
        // 带上 token，预检才走到 MVC；否则匿名请求会先被鉴权过滤器挡下，测不到跨源层。
        mockMvc.perform(options("/admin/process/approve")
                        .header("token", adminToken())
                        .header(HttpHeaders.ORIGIN, HOSTILE_ORIGIN)
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "POST")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_HEADERS, "token,content-type"))
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN))
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_HEADERS))
                .andExpect(header().doesNotExist(HttpHeaders.ACCESS_CONTROL_ALLOW_CREDENTIALS));
    }

    @Test
    void noControllerOrGlobalConfigurationEnablesCrossOrigin() {
        List<String> controllers = handlerMapping.getHandlerMethods().values().stream()
                .filter(this::carriesCrossOrigin)
                .map(handler -> handler.getBeanType().getSimpleName() + "#" + handler.getMethod().getName())
                .distinct()
                .toList();
        assertTrue(controllers.isEmpty(), "控制器不得自行放行跨源：" + controllers);

        // 任何 CorsConfigurationSource bean 都按违规处理，一个不排除。
        //
        // 不要改成「按包名前缀排除框架实现」：Spring 应用注册全局跨源的标准写法
        // （@Bean CorsConfigurationSource corsConfigurationSource() 返回
        // UrlBasedCorsConfigurationSource）用的正是 org.springframework.web.cors 下的类，
        // 任何 org.springframework. 前缀豁免都会静默放过它，让这条断言退化成恒绿（#331）。
        //
        // 上下文里应当是零个：Spring 7.1 起框架不再把自带的来源暴露成 bean（7.0 的
        // HandlerMappingIntrospector 既已删除），@CrossOrigin 由上面的断言覆盖。
        // 若未来某个 Spring 版本重新注册了框架自己的 bean，这里会变红——那是需要人
        // 判断一次的信号，方向是失败关闭，而不是失败放行。
        List<String> corsSources = registeredCorsSources(
                applicationContext.getBeansOfType(CorsConfigurationSource.class));
        assertTrue(corsSources.isEmpty(), "服务端不应注册 CorsConfigurationSource：" + corsSources);
        CorsRegistry registry = new ObservableCorsRegistry();
        applicationContext.getBeansOfType(WebMvcConfigurer.class).values()
                .forEach(configurer -> configurer.addCorsMappings(registry));
        assertTrue(((ObservableCorsRegistry) registry).configurations().isEmpty(),
                "服务端不应注册全局跨源映射");
    }

    /**
     * 反证：断言真的会红。上面那条用例在真实上下文里读到的 bean 是零个，恒绿无法自证；
     * 这里喂进一个「应用自己注册全局跨源」的标准写法，确认检测逻辑把它报出来。
     *
     * 用的正是 Spring 的 {@code UrlBasedCorsConfigurationSource}（{@code org.springframework.web.cors}
     * 包），所以任何按 {@code org.springframework.} 前缀豁免的写法都会让本用例变红（#331）。
     */
    @Test
    void corsSourceDetectionCatchesAnApplicationRegisteredSource() {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", new CorsConfiguration().applyPermitDefaultValues());
        Map<String, CorsConfigurationSource> beans = Map.of("corsConfigurationSource", source);

        List<String> detected = registeredCorsSources(beans);

        assertTrue(detected.size() == 1 && detected.get(0).contains("UrlBasedCorsConfigurationSource"),
                "检测逻辑漏掉了应用注册的全局跨源来源：" + detected);
    }

    /** {@code CorsRegistry#getCorsConfigurations} 是 protected，测试用子类读出注册结果。 */
    private static final class ObservableCorsRegistry extends CorsRegistry {

        Map<String, CorsConfiguration> configurations() {
            return getCorsConfigurations();
        }
    }

    /**
     * 把 bean 名与类型一起列出来：只看类型名会漏掉 bean 名，看断言失败的人要能一眼认出
     * 是哪个 bean 把跨源打开了。
     */
    private static List<String> registeredCorsSources(Map<String, CorsConfigurationSource> beans) {
        return beans.entrySet().stream()
                .map(entry -> entry.getKey() + " → " + entry.getValue().getClass().getName())
                .sorted()
                .toList();
    }

    private String adminToken() {
        return jwtHelper.createTokenPair(1L, "admin", 0L).token();
    }

    private boolean carriesCrossOrigin(HandlerMethod handler) {
        return AnnotatedElementUtils.hasAnnotation(handler.getBeanType(), CrossOrigin.class)
                || handler.hasMethodAnnotation(CrossOrigin.class);
    }
}
