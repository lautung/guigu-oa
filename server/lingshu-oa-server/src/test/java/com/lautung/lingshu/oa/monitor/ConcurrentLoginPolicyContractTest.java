package com.lautung.lingshu.oa.monitor;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.stp.StpUtil;
import com.lautung.lingshu.oa.auth.LoginAuthContractTest;
import com.lautung.lingshu.oa.support.ContractFixtures;
import com.lautung.lingshu.oa.support.InMemoryRedisTemplate;
import com.lautung.lingshu.oa.support.TestAuthTokens;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 同端互斥与最大并发会话上限的 HTTP 合同（#353）：
 * <ul>
 *     <li>{@code sa-token.is-concurrent=false} 时二次登录触发 {@code BE_REPLACED}（401 + 208），并同步作废旧端配对 Refresh Token。</li>
 *     <li>{@code sa-token.max-login-count=1} 时超出上限踢出最早会话（401 + 208），并同步作废其配对 Refresh Token。</li>
 * </ul>
 */
class ConcurrentLoginPolicyContractTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Nested
    @SpringBootTest(properties = {
            "spring.datasource.url=jdbc:h2:mem:lingshu_oa_mutex_contract;DB_CLOSE_DELAY=-1;DATABASE_TO_UPPER=FALSE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;INIT=CREATE DOMAIN IF NOT EXISTS DATETIME AS TIMESTAMP",
            "sa-token.is-concurrent=false"
    })
    @AutoConfigureMockMvc
    @ActiveProfiles("test")
    @Import(LoginAuthContractTest.InMemoryRedisConfig.class)
    class SameTerminalMutexTest {

        @Autowired
        private MockMvc mockMvc;

        @Autowired
        private JdbcTemplate jdbcTemplate;

        @Autowired
        private TestAuthTokens authTokens;

        @Autowired
        private RedisTemplate<String, String> redisTemplate;

        @BeforeEach
        void resetState() {
            ((InMemoryRedisTemplate) redisTemplate).clear();
            ContractFixtures.resetSeededUsers(jdbcTemplate);
        }

        @Test
        void secondLoginReplacesFirstAccessTokenAndDeletesPairedRefreshToken() throws Exception {
            LoginTokens first = login(mockMvc, authTokens, "admin", "111111");
            LoginTokens second = login(mockMvc, authTokens, "admin", "111111");

            assertEquals(NotLoginException.BE_REPLACED,
                    StpUtil.stpLogic.getLoginIdNotHandle(first.accessToken()));

            mockMvc.perform(get("/admin/system/index/info").header("token", first.accessToken()))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value(208));
            mockMvc.perform(post("/admin/system/index/refresh")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"refreshToken\":\"" + first.refreshToken() + "\"}"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value(208));

            mockMvc.perform(get("/admin/system/index/info").header("token", second.accessToken()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200));
            String refreshBody = mockMvc.perform(post("/admin/system/index/refresh")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"refreshToken\":\"" + second.refreshToken() + "\"}"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200))
                    .andReturn()
                    .getResponse()
                    .getContentAsString();
            String refreshedAccessToken = OBJECT_MAPPER.readTree(refreshBody)
                    .path("data").path("token").asString();

            mockMvc.perform(get("/admin/monitor/online/1/10").header("token", refreshedAccessToken))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.total").value(1))
                    .andExpect(jsonPath("$.data.records[0].sessionId").value(second.sessionId()))
                    .andExpect(jsonPath("$.data.records[0].current").value(true));
        }
    }

    @Nested
    @SpringBootTest(properties = {
            "spring.datasource.url=jdbc:h2:mem:lingshu_oa_max_login_contract;DB_CLOSE_DELAY=-1;DATABASE_TO_UPPER=FALSE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;INIT=CREATE DOMAIN IF NOT EXISTS DATETIME AS TIMESTAMP",
            "sa-token.is-concurrent=true",
            "sa-token.max-login-count=1"
    })
    @AutoConfigureMockMvc
    @ActiveProfiles("test")
    @Import(LoginAuthContractTest.InMemoryRedisConfig.class)
    class MaxLoginCountTest {

        @Autowired
        private MockMvc mockMvc;

        @Autowired
        private JdbcTemplate jdbcTemplate;

        @Autowired
        private TestAuthTokens authTokens;

        @Autowired
        private RedisTemplate<String, String> redisTemplate;

        @BeforeEach
        void resetState() {
            ((InMemoryRedisTemplate) redisTemplate).clear();
            ContractFixtures.resetSeededUsers(jdbcTemplate);
        }

        @Test
        void exceedingMaxLoginCountEvictsOldestSessionAndDeletesPairedRefreshToken() throws Exception {
            LoginTokens first = login(mockMvc, authTokens, "admin", "111111");
            LoginTokens second = login(mockMvc, authTokens, "admin", "111111");

            mockMvc.perform(get("/admin/system/index/info").header("token", first.accessToken()))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value(208));
            mockMvc.perform(post("/admin/system/index/refresh")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("{\"refreshToken\":\"" + first.refreshToken() + "\"}"))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.code").value(208));

            mockMvc.perform(get("/admin/system/index/info").header("token", second.accessToken()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.code").value(200));
            mockMvc.perform(get("/admin/monitor/online/1/10").header("token", second.accessToken()))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.data.total").value(1))
                    .andExpect(jsonPath("$.data.records[0].sessionId").value(second.sessionId()));
        }
    }

    private static LoginTokens login(
            MockMvc mockMvc,
            TestAuthTokens authTokens,
            String username,
            String password
    ) throws Exception {
        String body = mockMvc.perform(post("/admin/system/index/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"username\":\"" + username + "\",\"password\":\"" + password + "\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andReturn()
                .getResponse()
                .getContentAsString();
        JsonNode data = OBJECT_MAPPER.readTree(body).path("data");
        String accessToken = data.path("token").asString("");
        String refreshToken = data.path("refreshToken").asString("");
        return new LoginTokens(accessToken, refreshToken, authTokens.sessionIdOf(accessToken));
    }

    private record LoginTokens(String accessToken, String refreshToken, String sessionId) {
    }
}
