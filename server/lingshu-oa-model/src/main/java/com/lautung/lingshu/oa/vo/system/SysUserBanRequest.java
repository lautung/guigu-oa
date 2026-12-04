package com.lautung.lingshu.oa.vo.system;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.io.Serializable;

/**
 * 管理员临时封禁用户请求（#346 US 10）：与永久停用 {@code status=0} 正交，
 * 只在 Sa-Token 侧按秒封禁目标账号，不修改 {@code sys_user.status}。
 */
@Data
@Schema(description = "临时封禁用户请求")
public class SysUserBanRequest implements Serializable {

    private static final long serialVersionUID = 1L;

    @NotNull(message = "封禁时长不能为空")
    @Min(value = 1, message = "封禁时长必须大于 0 秒")
    @Max(value = 2592000, message = "封禁时长不能超过 30 天")
    @Schema(description = "封禁秒数（1 至 2592000）", requiredMode = Schema.RequiredMode.REQUIRED)
    private Long seconds;
}
