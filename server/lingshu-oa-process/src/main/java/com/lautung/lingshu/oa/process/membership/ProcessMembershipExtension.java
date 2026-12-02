package com.lautung.lingshu.oa.process.membership;

import com.lautung.lingshu.oa.model.process.Process;
import com.lautung.lingshu.oa.model.system.SysUser;

/**
 * Extension point for additional read-only members, such as 抄送 recipients.
 */
public interface ProcessMembershipExtension {

    boolean isMember(SysUser user, Process process);
}
