import request from '@/request/request'
import {
  groupRemoveRequest,
  groupWriteRequest,
  leaveRemoveRequest,
  leaveSaveRequest,
  leaveSubmitRequest,
  leaveUpdateRequest,
  overtimeRemoveRequest,
  overtimeSaveRequest,
  overtimeSubmitRequest,
  overtimeUpdateRequest,
  holidayRemoveRequest,
  holidayWriteRequest,
  ledgerGrantRequest,
  ledgerUsersRequest,
  leaveTypeOptionsRequest,
  leaveTypeRemoveRequest,
  leaveTypeWriteRequest,
  punchRequest,
  repairDayRequest,
  repairSaveRequest,
  repairUsersRequest,
  shiftRemoveRequest,
  shiftWriteRequest,
  todayRequest,
} from '@/config/attendance'
import type {
  ApiResponse,
  AttendanceDayStatusRecord,
  AttendanceGroupForm,
  AttendanceHolidayForm,
  AttendanceLeaveApplicationRecord,
  AttendanceLeaveApplyForm,
  AttendanceLeaveTypeForm,
  AttendanceLeaveTypeRecord,
  AttendanceLedgerGrantForm,
  AttendanceOvertimeApplicationRecord,
  AttendanceOvertimeApplyForm,
  AttendanceRepairForm,
  AttendanceRepairUserRecord,
  AttendanceShiftForm,
  AttendanceTodayRecord,
  EntityId,
} from '@/types/domain'

export function saveOrUpdateShift(form: AttendanceShiftForm): Promise<ApiResponse<void>> {
  return request(shiftWriteRequest(form))
}

export function removeShift(id: EntityId): Promise<ApiResponse<void>> {
  return request(shiftRemoveRequest(id))
}

export function saveOrUpdateGroup(form: AttendanceGroupForm): Promise<ApiResponse<void>> {
  return request(groupWriteRequest(form))
}

export function removeGroup(id: EntityId): Promise<ApiResponse<void>> {
  return request(groupRemoveRequest(id))
}

export function saveOrUpdateHoliday(form: AttendanceHolidayForm): Promise<ApiResponse<void>> {
  return request(holidayWriteRequest(form))
}

export function removeHoliday(id: EntityId): Promise<ApiResponse<void>> {
  return request(holidayRemoveRequest(id))
}

/** 办事打卡（#279）：登录即有，只读本人。 */
export function fetchTodayAttendance(): Promise<ApiResponse<AttendanceTodayRecord>> {
  return request(todayRequest())
}

export function punchAttendance(slot: number): Promise<ApiResponse<AttendanceTodayRecord>> {
  return request(punchRequest(slot))
}
/** 补卡页成员候选（按数据范围，姓名/用户名包含匹配）。 */
export function fetchRepairUsers(name = ''): Promise<ApiResponse<AttendanceRepairUserRecord[]>> {
  return request(repairUsersRequest(name))
}

/** 指定成员+日期的当前槽位状态（下钻也受数据范围约束）。 */
export function fetchRepairDay(
  userId: EntityId,
  date: string,
): Promise<ApiResponse<AttendanceDayStatusRecord>> {
  return request(repairDayRequest(userId, date))
}

/** 补卡：追加来源「补卡」的流水行，可只补一槽。 */
export function saveAttendanceRepair(
  form: AttendanceRepairForm,
): Promise<ApiResponse<AttendanceDayStatusRecord>> {
  return request(repairSaveRequest(form))
}
/** 类型选项（含停用类型，供流水筛选）；发放下拉再按余额/启用过滤。 */
export function fetchLeaveTypeOptions(): Promise<ApiResponse<AttendanceLeaveTypeRecord[]>> {
  return request(leaveTypeOptionsRequest())
}

export function saveOrUpdateLeaveType(form: AttendanceLeaveTypeForm): Promise<ApiResponse<void>> {
  return request(leaveTypeWriteRequest(form))
}

export function removeLeaveType(id: EntityId): Promise<ApiResponse<void>> {
  return request(leaveTypeRemoveRequest(id))
}
/** 发放成员候选（按数据范围，姓名/用户名包含匹配）。 */
export function fetchLedgerUsers(name = ''): Promise<ApiResponse<AttendanceRepairUserRecord[]>> {
  return request(ledgerUsersRequest(name))
}

/** 发放/调整：一次多人，每人一行；负数即冲抵。 */
export function grantAttendanceLeave(
  form: AttendanceLedgerGrantForm,
): Promise<ApiResponse<number>> {
  return request(ledgerGrantRequest(form))
}

// ---------------- 我的申请（请假 / 加班，#282） ----------------

export function saveMyLeaveApplication(
  form: AttendanceLeaveApplyForm,
): Promise<ApiResponse<AttendanceLeaveApplicationRecord>> {
  return request(leaveSaveRequest(form))
}

export function updateMyLeaveApplication(
  form: AttendanceLeaveApplyForm,
): Promise<ApiResponse<AttendanceLeaveApplicationRecord>> {
  return request(leaveUpdateRequest(form))
}

export function removeMyLeaveApplication(id: EntityId): Promise<ApiResponse<void>> {
  return request(leaveRemoveRequest(id))
}

/** 提交请假单：幂等键由客户端生成，同键重放返回同一条审批。 */
export function submitMyLeaveApplication(
  id: EntityId,
  idempotencyKey: string,
): Promise<ApiResponse<AttendanceLeaveApplicationRecord>> {
  return request(leaveSubmitRequest(id, idempotencyKey))
}
export function saveMyOvertimeApplication(
  form: AttendanceOvertimeApplyForm,
): Promise<ApiResponse<AttendanceOvertimeApplicationRecord>> {
  return request(overtimeSaveRequest(form))
}

export function updateMyOvertimeApplication(
  form: AttendanceOvertimeApplyForm,
): Promise<ApiResponse<AttendanceOvertimeApplicationRecord>> {
  return request(overtimeUpdateRequest(form))
}

export function removeMyOvertimeApplication(id: EntityId): Promise<ApiResponse<void>> {
  return request(overtimeRemoveRequest(id))
}

/** 提交加班单：幂等键由客户端生成，同键重放返回同一条审批。 */
export function submitMyOvertimeApplication(
  id: EntityId,
  idempotencyKey: string,
): Promise<ApiResponse<AttendanceOvertimeApplicationRecord>> {
  return request(overtimeSubmitRequest(id, idempotencyKey))
}
