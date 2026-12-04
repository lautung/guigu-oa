package com.lautung.lingshu.oa.auth;

import cn.dev33.satoken.SaManager;
import cn.dev33.satoken.stp.StpUtil;
import com.jayway.jsonpath.JsonPath;
import com.lautung.lingshu.oa.common.result.Result;
import com.lautung.lingshu.oa.framework.operlog.BusinessType;
import com.lautung.lingshu.oa.framework.operlog.OperLog;
import com.lautung.lingshu.oa.security.authz.BackofficeCheck;
import com.lautung.lingshu.oa.security.authz.SafeCheck;
import com.lautung.lingshu.oa.security.session.TokenSessionService;
import com.lautung.lingshu.oa.support.ContractFixtures;
import com.lautung.lingshu.oa.support.InMemoryRedisTemplate;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 二级认证（@SafeCheck）与细分认证失效原因的端到端 HTTP 合同（#354）：
 * <ul>
 *     <li>未完成二级认证时返回 code=210 + data.reason=SAFE_AUTH_REQUIRED + service，且不产生 OperLog 行；</li>
 *     <li>{@code openSafe} 校验当前用户密码（错密 201 不入登录限流），成功后 {@code isSafe} 与受保护敏感端点放行并记录 OperLog；</li>
 *     <li>拦截顺位保持 {@code @Valid} (201) -> {@code @BackofficeCheck} (205) -> {@code @SafeCheck} (210) -> {@code @OperLog}；</li>
 *     <li>同端互斥顶号（BE_REPLACED）、强退（KICK_OUT）与临时封禁（ACCOUNT_BANNED）在响应中明确区分。</li>
 * </ul>
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:lingshu_oa_safe_auth_contract;DB_CLOSE_DELAY=-1;DATABASE_TO_UPPER=FALSE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;INIT=CREATE DOMAIN IF NOT EXISTS DATETIME AS TIMESTAMP")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({LoginAuthContractTest.InMemoryRedisConfig.class, SafeAuthContractTest.SafeTestEndpointsConfig.class})
class SafeAuthContractTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private RedisTemplate<String, String> redisTemplate;

    @Autowired
    private TokenSessionService tokenSessionService;

    @BeforeEach
    void setUp() {
        ((InMemoryRedisTemplate) redisTemplate).clear();
        SaManager.getConfig().setIsConcurrent(true);
        ContractFixtures.resetSeededUsers(jdbcTemplate);
        jdbcTemplate.update("DELETE FROM sys_oper_log");
        jdbcTemplate.update("DELETE FROM sys_login_log");
    }

    @AfterEach
    void tearDown() {
        SaManager.getConfig().setIsConcurrent(true);
        ContractFixtures.resetSeededUsers(jdbcTemplate);
        jdbcTemplate.update("DELETE FROM sys_oper_log");
        jdbcTemplate.update("DELETE FROM sys_login_log");
    }

    @Test
    void safeEndpointsRequireAuthentication() throws Exception {
        mockMvc.perform(get("/admin/system/index/isSafe"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(208))
                .andExpect(jsonPath("$.data.reason").value("INVALID_TOKEN"));

        mockMvc.perform(post("/admin/system/index/openSafe")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"111111\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(208))
                .andExpect(jsonPath("$.data.reason").value("INVALID_TOKEN"));
    }

    @Test
    void safeCheckRejectsWith210AndZeroOperLogsThenAllowsAfterValidOpenSafe() throws Exception {
        String token = loginToken("admin", "111111", "203.0.113.71");
        int loginLogsBefore = loginLogCount("admin");

        mockMvc.perform(get("/admin/system/index/isSafe").header("token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.safe").value(false))
                .andExpect(jsonPath("$.data.service").value("default"));

        // 未完成二级认证：返回 210 且不进入 OperLogAspect
        mockMvc.perform(post("/test/safe-auth/default")
                        .header("token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"target\":\"alice\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(210))
                .andExpect(jsonPath("$.message").value("敏感操作需要二级认证"))
                .andExpect(jsonPath("$.data.reason").value("SAFE_AUTH_REQUIRED"))
                .andExpect(jsonPath("$.data.service").value("default"));
        assertEquals(0, operLogCount(), "210 rejection must not enter OperLogAspect");

        // 空白密码走 @Valid 201
        mockMvc.perform(post("/admin/system/index/openSafe")
                        .header("token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.message").value("密码不能为空"));

        // 错误密码返回 201 且不计入登录失败审计或限流
        for (int attempt = 0; attempt < 6; attempt++) {
            mockMvc.perform(post("/admin/system/index/openSafe")
                            .header("token", token)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"password\":\"wrong-" + attempt + "\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(201))
                    .andExpect(jsonPath("$.message").value("密码错误"));
        }
        assertEquals(loginLogsBefore, loginLogCount("admin"));

        mockMvc.perform(get("/admin/system/index/isSafe").header("token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.safe").value(false));

        // 正确密码开启默认二级认证
        mockMvc.perform(post("/admin/system/index/openSafe")
                        .header("token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"111111\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.safe").value(true))
                .andExpect(jsonPath("$.data.service").value("default"));

        mockMvc.perform(get("/admin/system/index/isSafe").header("token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.safe").value(true));

        // 默认 service 的二级认证通过 default 端点，但不越权放行命名 service
        mockMvc.perform(post("/test/safe-auth/default")
                        .header("token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"target\":\"alice\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value("default-ok:alice"));
        assertEquals(1, operLogCount());

        mockMvc.perform(post("/test/safe-auth/export")
                        .header("token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"target\":\"users\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(210))
                .andExpect(jsonPath("$.data.reason").value("SAFE_AUTH_REQUIRED"))
                .andExpect(jsonPath("$.data.service").value("sensitive-export"));
        assertEquals(1, operLogCount());

        // 开启指定 service 后放行对应端点
        mockMvc.perform(post("/admin/system/index/openSafe")
                        .header("token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"password\":\"111111\",\"service\":\"sensitive-export\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data.service").value("sensitive-export"));

        mockMvc.perform(get("/admin/system/index/isSafe")
                        .param("service", "sensitive-export")
                        .header("token", token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.safe").value(true))
                .andExpect(jsonPath("$.data.service").value("sensitive-export"));

        mockMvc.perform(post("/test/safe-auth/export")
                        .header("token", token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"target\":\"users\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value("export-ok:users"));
        assertEquals(2, operLogCount());
    }

    @Test
    void validationAndBackofficePermissionRunBeforeSafeCheck() throws Exception {
        String userToken = loginToken("user", "111111", "203.0.113.72");

        // 1. @Valid 先于 @BackofficeCheck 与 @SafeCheck
        mockMvc.perform(post("/test/safe-auth/default")
                        .header("token", userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.message").value("目标不能为空"));

        // 2. @BackofficeCheck (200) 先于 @SafeCheck (210)：无后台权限返回 205，不提示二级认证
        mockMvc.perform(post("/test/safe-auth/default")
                        .header("token", userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"target\":\"alice\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(205))
                .andExpect(jsonPath("$.message").value("没有操作权限"));

        assertEquals(0, operLogCount());
    }

    @Test
    void distinguishesReplacedKickOutAndTemporaryBanReasons() throws Exception {
        // 1. 同端互斥顶号（BE_REPLACED）
        SaManager.getConfig().setIsConcurrent(false);
        String firstToken = loginToken("admin", "111111", "203.0.113.80");
        String secondToken = loginToken("admin", "111111", "203.0.113.81");

        mockMvc.perform(get("/admin/system/index/info").header("token", firstToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(208))
                .andExpect(jsonPath("$.message").value("账号已在其他设备登录，当前会话已被顶下线"))
                .andExpect(jsonPath("$.data.reason").value("BE_REPLACED"));

        // 2. 强制下线（KICK_OUT）
        SaManager.getConfig().setIsConcurrent(true);
        String thirdToken = loginToken("admin", "111111", "203.0.113.82");
        String secondSessionId = StpUtil.getTokenSessionByToken(secondToken)
                .getString(TokenSessionService.KEY_SESSION_ID);

        mockMvc.perform(post("/admin/monitor/online/{sessionId}/forceLogout", secondSessionId)
                        .header("token", thirdToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200));

        mockMvc.perform(get("/admin/system/index/info").header("token", secondToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(208))
                .andExpect(jsonPath("$.message").value("当前会话已被管理员强制下线"))
                .andExpect(jsonPath("$.data.reason").value("KICK_OUT"));

        // 3. 临时封禁（ACCOUNT_BANNED）
        String userLogin = loginBody("user", "111111", "203.0.113.83");
        String userToken = JsonPath.read(userLogin, "$.data.token");
        String userRefresh = JsonPath.read(userLogin, "$.data.refreshToken");
        tokenSessionService.disableUser(2L, 300);

        mockMvc.perform(get("/admin/system/index/info").header("token", userToken))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(209))
                .andExpect(jsonPath("$.message").value("账号已被临时封禁"))
                .andExpect(jsonPath("$.data.reason").value("ACCOUNT_BANNED"));

        mockMvc.perform(post("/admin/system/index/refresh")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"refreshToken\":\"" + userRefresh + "\"}"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(209))
                .andExpect(jsonPath("$.message").value("账号已被临时封禁"))
                .andExpect(jsonPath("$.data.reason").value("ACCOUNT_BANNED"));
    }

    private String loginToken(String username, String password, String ip) throws Exception {
        return JsonPath.read(loginBody(username, password, ip), "$.data.token");
    }

    private String loginBody(String username, String password, String ip) throws Exception {
        return mockMvc.perform(post("/admin/system/index/login")
                        .header("X-Forwarded-For", ip)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn()
                .getResponse()
                .getContentAsString();
    }

    private int operLogCount() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM sys_oper_log", Integer.class);
    }

    private int loginLogCount(String username) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM sys_login_log WHERE username = ?", Integer.class, username);
    }

    @TestConfiguration
    static class SafeTestEndpointsConfig {

        @Bean
        SafeTestController safeTestController() {
            return new SafeTestController();
        }
    }

    @RestController
    @RequestMapping("/test/safe-auth")
    static class SafeTestController {

        @BackofficeCheck(value = "/system/sysUser", permission = "system:user:resetPwd")
        @SafeCheck
        @OperLog(title = "二级认证测试·默认", businessType = BusinessType.OTHER)
        @PostMapping("/default")
        public Result<String> defaultSensitive(@Valid @RequestBody SafePayload payload) {
            return Result.ok("default-ok:" + payload.getTarget());
        }

        @BackofficeCheck(value = "/system/sysUser", permission = "system:user:export")
        @SafeCheck("sensitive-export")
        @OperLog(title = "二级认证测试·导出", businessType = BusinessType.OTHER)
        @PostMapping("/export")
        public Result<String> exportSensitive(@Valid @RequestBody SafePayload payload) {
            return Result.ok("export-ok:" + payload.getTarget());
        }
    }

    static class SafePayload {

        @NotBlank(message = "目标不能为空")
        private String target;

        public String getTarget() {
            return target;
        }

        public void setTarget(String target) {
            this.target = target;
        }
    }
}
