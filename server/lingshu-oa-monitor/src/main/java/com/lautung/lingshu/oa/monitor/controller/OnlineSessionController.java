package com.lautung.lingshu.oa.monitor.controller;

import com.lautung.lingshu.oa.common.result.Result;
import com.lautung.lingshu.oa.framework.config.exception.BusinessException;
import com.lautung.lingshu.oa.framework.operlog.BusinessType;
import com.lautung.lingshu.oa.framework.operlog.OperLog;
import com.lautung.lingshu.oa.monitor.service.OnlineSessionService;
import com.lautung.lingshu.oa.security.authz.BackofficeCheck;
import com.lautung.lingshu.oa.security.custom.LoginUserInfoHelper;
import com.lautung.lingshu.oa.security.session.TokenSessionService;
import com.lautung.lingshu.oa.vo.monitor.OnlineSessionQueryVo;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 在线用户后台接口（#353 切至 Sa-Token 原生会话）：页面授予覆盖读，强退另要按钮点。
 *
 * <p>一行 = 一次登录；强退只作废那一个 sessionId（踢出 Access Token 并同步删除配对 Refresh Token），
 * 不改用户状态。强退自己那台时下一次请求按 208 处理，客户端沿用清凭证回登录页。
 */
@Tag(name = "在线用户接口")
@RestController
@RequestMapping("/admin/monitor/online")
public class OnlineSessionController {

    private final OnlineSessionService onlineSessionService;

    private final TokenSessionService tokenSessionService;

    public OnlineSessionController(
            OnlineSessionService onlineSessionService,
            TokenSessionService tokenSessionService) {
        this.onlineSessionService = onlineSessionService;
        this.tokenSessionService = tokenSessionService;
    }

    @BackofficeCheck("/monitor/online")
    @Operation(summary = "在线用户分页查询")
    @GetMapping("{page}/{limit}")
    public Result index(@PathVariable Long page,
                        @PathVariable Long limit,
                        OnlineSessionQueryVo queryVo) {
        return Result.ok(onlineSessionService.page(
                page, limit, queryVo, LoginUserInfoHelper.getSessionId()));
    }

    @BackofficeCheck(value = "/monitor/online", permission = "monitor:online:forceLogout")
    @Operation(summary = "强制一个会话下线")
    @OperLog(title = "在线用户·强退", businessType = BusinessType.OTHER)
    @PostMapping("{sessionId}/forceLogout")
    public Result forceLogout(@PathVariable String sessionId) {
        if (!tokenSessionService.forceLogout(sessionId)) {
            throw new BusinessException(201, "会话不存在");
        }
        return Result.ok();
    }
}
