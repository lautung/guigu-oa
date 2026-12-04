package com.lautung.lingshu.oa.vo.system;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * 敏感操作二级认证请求（#354）：校验当前用户密码后在当前会话开启短暂的二级认证窗口。
 */
@Schema(description = "开启二级认证请求")
public class OpenSafeVo {

    @NotBlank(message = "密码不能为空")
    @Schema(description = "当前用户密码")
    private String password;

    @Size(max = 64, message = "二级认证业务标识不能超过 64 个字符")
    @Schema(description = "二级认证业务标识，缺省为 default")
    private String service;

    public String getPassword() {
        return password;
    }

    public void setPassword(String password) {
        this.password = password;
    }

    public String getService() {
        return service;
    }

    public void setService(String service) {
        this.service = service;
    }
}
