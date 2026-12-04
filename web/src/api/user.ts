import request from '@/request/request'
import type { ApiResponse, LoginCredentials, LoginTokens, UserInfo } from '@/types/domain'

export function login(data: LoginCredentials): Promise<ApiResponse<LoginTokens>> {
  return request({
    url: '/admin/system/index/login',
    method: 'post',
    data,
  })
}

export function getInfo(): Promise<ApiResponse<UserInfo>> {
  return request({
    url: '/admin/system/index/info',
    method: 'get',
  })
}

export function logout(refreshToken: string): Promise<ApiResponse<void>> {
  return request({
    url: '/admin/system/index/logout',
    method: 'post',
    data: { refreshToken },
  })
}

export function openSafe(
  password: string,
  service?: string,
): Promise<ApiResponse<{ safe: boolean; service: string }>> {
  return request({
    url: '/admin/system/index/openSafe',
    method: 'post',
    data: service ? { password, service } : { password },
  })
}

export function isSafe(service?: string): Promise<ApiResponse<{ safe: boolean; service: string }>> {
  return request({
    url: '/admin/system/index/isSafe',
    method: 'get',
    ...(service ? { params: { service } } : {}),
  })
}
