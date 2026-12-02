import Cookies from 'js-cookie'

const TokenKey = 'lingshu_oa_client_token'
const RefreshTokenKey = 'lingshu_oa_client_refresh_token'
const EntryKey = 'lingshu_oa_client_entry'

export function getEntryId(): string | undefined {
  return Cookies.get(EntryKey)
}

export function setEntryId(entryId: string): void {
  Cookies.set(EntryKey, entryId)
}

export function getToken(): string | undefined {
  return Cookies.get(TokenKey)
}

export function setToken(token: string): void {
  Cookies.set(TokenKey, token)
}

export function getRefreshToken(): string | undefined {
  return Cookies.get(RefreshTokenKey)
}

export function setRefreshToken(token: string): void {
  Cookies.set(RefreshTokenKey, token)
}

export function removeRefreshToken(): void {
  return Cookies.remove(RefreshTokenKey)
}

export function removeToken(): void {
  Cookies.remove(TokenKey)
  Cookies.remove(EntryKey)
  return removeRefreshToken()
}
