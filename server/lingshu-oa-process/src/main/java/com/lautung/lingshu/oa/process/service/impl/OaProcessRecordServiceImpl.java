package com.lautung.lingshu.oa.process.service.impl;

import com.lautung.lingshu.oa.model.process.ProcessRecord;
import com.lautung.lingshu.oa.model.system.SysUser;
import com.lautung.lingshu.oa.process.ProcessApprovalSupport.ApprovalAction;
import com.lautung.lingshu.oa.process.mapper.OaProcessRecordMapper;
import com.lautung.lingshu.oa.process.service.OaProcessRecordService;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import org.springframework.stereotype.Service;

/**
 * <p>
 * 审批记录 服务实现类
 * </p>
 *
 * @since 2023-02-15
 */
@Service
public class OaProcessRecordServiceImpl extends ServiceImpl<OaProcessRecordMapper, ProcessRecord> implements OaProcessRecordService {

    @Override
    public void record(Long processId, ApprovalAction action, SysUser operator) {
        ProcessRecord processRecord = new ProcessRecord();
        processRecord.setProcessId(processId);
        processRecord.setActionType(action.actionType().name());
        processRecord.setStatus(action.status());
        processRecord.setDescription(action.description());
        processRecord.setTargetUserId(action.targetUserId());
        processRecord.setTargetUserName(action.targetUserName());
        processRecord.setOperateUser(operator.getName());
        processRecord.setOperateUserId(operator.getId());
        baseMapper.insert(processRecord);
    }
}
