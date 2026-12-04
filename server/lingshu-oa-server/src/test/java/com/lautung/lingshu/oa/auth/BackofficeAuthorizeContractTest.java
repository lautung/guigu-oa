package com.lautung.lingshu.oa.auth;

import com.lautung.lingshu.oa.common.jwt.JwtHelper;
import com.lautung.lingshu.oa.common.result.Result;
import com.lautung.lingshu.oa.framework.operlog.BusinessType;
import com.lautung.lingshu.oa.framework.operlog.OperLog;
import com.lautung.lingshu.oa.security.authz.BackofficeCheck;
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
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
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
 * 自定义后台门禁注解 {@link BackofficeCheck} 的端到端 HTTP 合同（#348）：
 * 验证真实 Spring AOP 代理下 {@code @Valid}（201）先于门禁（205）、205 拒签零操作日志、
 * 页面/按钮双重校验以及多按钮 OR 语义。
 */
@SpringBootTest(properties = "spring.datasource.url=jdbc:h2:mem:lingshu_oa_backoffice_authorize_contract;DB_CLOSE_DELAY=-1;DATABASE_TO_UPPER=FALSE;CASE_INSENSITIVE_IDENTIFIERS=TRUE;INIT=CREATE DOMAIN IF NOT EXISTS DATETIME AS TIMESTAMP")
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import({LoginAuthContractTest.InMemoryRedisConfig.class,
        BackofficeAuthorizeContractTest.TestGateEndpointsConfig.class})
class BackofficeAuthorizeContractTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private JwtHelper jwtHelper;

    @BeforeEach
    void clearLogs() {
        jdbcTemplate.update("DELETE FROM sys_oper_log");
    }

    @AfterEach
    void cleanUpFixtures() {
        jdbcTemplate.update("DELETE FROM sys_oper_log");
        jdbcTemplate.update("DELETE FROM sys_user_role WHERE user_id IN (101, 102)");
        jdbcTemplate.update("DELETE FROM sys_role_menu WHERE role_id IN (101, 102)");
        jdbcTemplate.update("DELETE FROM sys_user WHERE id IN (101, 102)");
        jdbcTemplate.update("DELETE FROM sys_role WHERE id IN (101, 102)");
    }

    @Test
    void validationRunsBeforeBackofficeCheckAndLeavesZeroOperLogs() throws Exception {
        mockMvc.perform(post("/test/backoffice-check/write")
                        .header("token", jwtHelper.createTokenPair(2L, "user", 0L).token())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(201))
                .andExpect(jsonPath("$.message").value("名称不能为空"));

        assertEquals(0, operLogCount());
    }

    @Test
    void pageOnlyCheckAllowsGrantedPageAndDeniesUnauthenticatedOrRoleless() throws Exception {
        mockMvc.perform(get("/test/backoffice-check/read"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value(208));

        mockMvc.perform(get("/test/backoffice-check/read")
                        .header("token", jwtHelper.createTokenPair(2L, "user", 0L).token()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(205))
                .andExpect(jsonPath("$.message").value("没有操作权限"));

        grantPath(101L, 101L, "check-page", "/system/sysUser");

        mockMvc.perform(get("/test/backoffice-check/read")
                        .header("token", tokenOf(101L, "check-page")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value("read-ok"));
    }

    @Test
    void deniedWriteProducesZeroOperLogRowsAndGrantedPagePlusButtonProducesOneRow() throws Exception {
        grantPath(101L, 101L, "check-write", "/system/sysUser");

        mockMvc.perform(post("/test/backoffice-check/write")
                        .header("token", tokenOf(101L, "check-write"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"alice\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(205))
                .andExpect(jsonPath("$.message").value("没有操作权限"));
        assertEquals(0, operLogCount(), "205 rejection from @BackofficeCheck must leave zero sys_oper_log rows");

        grantPermission(102L, 102L, "check-btn-only", "system:user:add");
        mockMvc.perform(post("/test/backoffice-check/write")
                        .header("token", tokenOf(102L, "check-btn-only"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"alice\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(205))
                .andExpect(jsonPath("$.message").value("没有操作权限"));
        assertEquals(0, operLogCount(), "button-only grant without page must be denied with zero log rows");

        grantPermission(101L, 101L, "check-write", "system:user:add");
        mockMvc.perform(post("/test/backoffice-check/write")
                        .header("token", tokenOf(101L, "check-write"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"name\":\"alice\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value("write-ok"));
        assertEquals(1, operLogCount());
    }

    @Test
    void multiPermissionCheckAllowsWhenEitherButtonMatchesAndDeniesOtherwise() throws Exception {
        grantPath(101L, 101L, "check-either-add", "/system/notice");
        mockMvc.perform(post("/test/backoffice-check/either")
                        .header("token", tokenOf(101L, "check-either-add")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(205))
                .andExpect(jsonPath("$.message").value("没有操作权限"));
        assertEquals(0, operLogCount());

        grantPermission(101L, 101L, "check-either-add", "system:notice:add");
        mockMvc.perform(post("/test/backoffice-check/either")
                        .header("token", tokenOf(101L, "check-either-add")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value("either-ok"));

        grantPath(102L, 102L, "check-either-edit", "/system/notice");
        grantPermission(102L, 102L, "check-either-edit", "system:notice:edit");
        mockMvc.perform(post("/test/backoffice-check/either")
                        .header("token", tokenOf(102L, "check-either-edit")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.data").value("either-ok"));
        assertEquals(2, operLogCount());
    }

    private String tokenOf(long userId, String username) {
        return jwtHelper.createTokenPair(userId, username, 0L).token();
    }

    private int operLogCount() {
        return jdbcTemplate.queryForObject("SELECT COUNT(*) FROM sys_oper_log", Integer.class);
    }

    private void grantPath(long roleId, long userId, String username, String menuPath) {
        createUserIfMissing(userId, username);
        Integer menuId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_menu WHERE path = ? AND is_deleted = 0", Integer.class, menuPath);
        grantMenuId(roleId, userId, menuId);
    }

    private void grantPermission(long roleId, long userId, String username, String permission) {
        createUserIfMissing(userId, username);
        Integer menuId = jdbcTemplate.queryForObject(
                "SELECT id FROM sys_menu WHERE perms = ? AND type = 2 AND is_deleted = 0",
                Integer.class, permission);
        grantMenuId(roleId, userId, menuId);
    }

    private void grantMenuId(long roleId, long userId, Integer menuId) {
        if (count("SELECT COUNT(*) FROM sys_role WHERE id = " + roleId) == 0) {
            jdbcTemplate.update(
                    "INSERT INTO sys_role (id, role_name, role_code, is_deleted) VALUES (?, ?, ?, 0)",
                    roleId, "check-" + roleId, "check_" + roleId);
            jdbcTemplate.update(
                    "INSERT INTO sys_user_role (role_id, user_id, is_deleted) VALUES (?, ?, 0)",
                    roleId, userId);
        }
        jdbcTemplate.update(
                "INSERT INTO sys_role_menu (role_id, menu_id, is_deleted) VALUES (?, ?, 0)",
                roleId, menuId);
    }

    private void createUserIfMissing(long userId, String username) {
        if (count("SELECT COUNT(*) FROM sys_user WHERE id = " + userId) == 0) {
            jdbcTemplate.update(
                    "INSERT INTO sys_user (id, username, password, name, status, is_deleted) "
                            + "VALUES (?, ?, '', ?, 1, 0)", userId, username, username);
        }
    }

    private int count(String sql) {
        return jdbcTemplate.queryForObject(sql, Integer.class);
    }

    @TestConfiguration
    static class TestGateEndpointsConfig {

        @Bean
        TestBackofficeCheckController testBackofficeCheckController() {
            return new TestBackofficeCheckController();
        }
    }

    @RestController
    @RequestMapping("/test/backoffice-check")
    static class TestBackofficeCheckController {

        @BackofficeCheck("/system/sysUser")
        @GetMapping("/read")
        public Result<String> read() {
            return Result.ok("read-ok");
        }

        @BackofficeCheck(value = "/system/sysUser", permission = "system:user:add")
        @OperLog(title = "门禁测试·新增", businessType = BusinessType.CREATE)
        @PostMapping("/write")
        public Result<String> write(@Valid @RequestBody TestWritePayload payload) {
            return Result.ok("write-ok");
        }

        @BackofficeCheck(value = "/system/notice", permission = {"system:notice:add", "system:notice:edit"})
        @OperLog(title = "门禁测试·上传", businessType = BusinessType.OTHER)
        @PostMapping("/either")
        public Result<String> either() {
            return Result.ok("either-ok");
        }
    }

    static class TestWritePayload {

        @NotBlank(message = "名称不能为空")
        private String name;

        public String getName() {
            return name;
        }

        public void setName(String name) {
            this.name = name;
        }
    }
}
