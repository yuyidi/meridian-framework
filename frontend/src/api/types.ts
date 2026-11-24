export interface HealthResponse {
  service: string;
  status: string;
}

export interface ApiResult<T> {
  code: string | number;
  message: string;
  data: T | null;
  traceId?: string | null;
}

export interface TokenUser {
  id: string;
  username: string;
  nickname: string;
  roles: string[];
}

export interface LoginResponse {
  accessToken: string;
  expiresIn: number;
  user: TokenUser;
}

export type RefreshResponse = LoginResponse;

export interface ProfileResponse {
  id: string;
  username: string;
  nickname: string;
  email: string | null;
  phone: string | null;
  roles: string[];
}

export interface ProfileUpdateRequest {
  nickname: string;
  email: string | null;
  phone: string | null;
}

export interface PasswordChangeRequest {
  currentPassword: string;
  newPassword: string;
}

export interface MenuNode {
  id: string;
  parentId: string | null;
  name: string;
  type: number;
  routePath: string | null;
  componentKey: string | null;
  permission: string | null;
  icon: string | null;
  sort: number;
  visible: boolean;
  children: MenuNode[];
}
