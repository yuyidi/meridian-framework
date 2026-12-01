import type { ApiResult } from '../types';

export type { ApiResult };

export interface PageResult<T> {
  records: T[];
  total: number;
  page: number;
  size: number;
}

export interface OrgTreeResponse {
  id: string;
  parentId: string | null;
  name: string;
  path: string;
  sort: number;
  status: number;
  children: OrgTreeResponse[];
}

export interface OrgDetailResponse {
  id: string;
  parentId: string | null;
  name: string;
  path: string;
  sort: number;
  status: number;
  remark: string | null;
}

export interface OrgCreateRequest {
  name: string;
  parentId: string | null;
  sort: number;
  status: number;
  remark: string | null;
}

export type OrgUpdateRequest = OrgCreateRequest;

export interface MenuDetailResponse {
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
  status: number;
  remark: string | null;
  children: MenuDetailResponse[];
}

export interface MenuSaveRequest {
  name: string;
  type: number;
  parentId: string | null;
  routePath: string | null;
  componentKey: string | null;
  permission: string | null;
  icon: string | null;
  sort: number;
  visible: boolean;
  status: number;
  remark: string | null;
}

export type MenuCreateRequest = MenuSaveRequest;
export type MenuUpdateRequest = MenuSaveRequest;

export type RoleDataScope = 'ALL' | 'ORG_AND_CHILDREN' | 'ORG_ONLY' | 'SELF';

export interface RoleSummaryResponse {
  id: string;
  name: string;
  code: string;
  status: number;
  dataScope?: RoleDataScope;
}

export interface RoleDetailResponse extends RoleSummaryResponse {
  description: string | null;
  createdAt: string | null;
}

export interface RoleCreateRequest {
  name: string;
  code: string;
  description: string | null;
  status: number;
  dataScope?: RoleDataScope;
}

export interface RoleUpdateRequest {
  name: string;
  description: string | null;
  status: number;
  dataScope?: RoleDataScope;
}

export interface RoleMenuResponse {
  roleId: string;
  menuIds: string[];
}

export interface RoleMenuAssignRequest {
  menuIds: string[];
}

export interface UserPageRequest {
  page: number;
  size: number;
  keyword?: string;
  status?: number;
}

export interface UserPageResponse {
  id: string;
  username: string;
  nickname: string;
  email: string | null;
  phone: string | null;
  orgId: string | null;
  status: number;
  createdAt: string | null;
}

export interface UserDetailResponse {
  id: string;
  username: string;
  nickname: string;
  email: string | null;
  phone: string | null;
  orgId: string;
  orgName: string;
  status: number;
  roleIds: string[];
  roleNames: string[];
  lastLoginAt: string | null;
  createdAt: string | null;
  remark: string | null;
}

export interface UserCreateRequest {
  username: string;
  nickname: string;
  password: string;
  email: string | null;
  phone: string | null;
  orgId: string;
  roleIds: string[];
  status: number;
  remark: string | null;
}

export interface UserUpdateRequest {
  nickname: string;
  email: string | null;
  phone: string | null;
  orgId: string;
  roleIds: string[];
  remark: string | null;
}

export interface UserRolesResponse {
  userId: string;
  roleIds: string[];
}

export interface UserRoleAssignRequest {
  roleIds: string[];
}

export interface ConfigResponse {
  id: string;
  configKey: string;
  configName: string;
  configValue: string;
  valueType: string;
  description: string | null;
}

export interface ConfigUpdateItem {
  configKey: string;
  configValue: string;
}

export interface DictTypePageRequest {
  page: number;
  size: number;
  keyword?: string;
  status?: number;
}

export interface DictTypeResponse {
  id: string;
  code: string;
  name: string;
  status: number;
  remark: string | null;
  itemCount: number;
  createdAt: string;
}

export interface DictTypeCreateRequest {
  code: string;
  name: string;
  status: number;
  remark: string | null;
}

export interface DictTypeUpdateRequest {
  code: string;
  name: string;
  status: number;
  remark: string | null;
}

export interface DictItemPageRequest {
  page: number;
  size: number;
  keyword?: string;
  status?: number;
}

export interface DictItemResponse {
  id: string;
  typeId: string;
  label: string;
  value: string;
  sort: number;
  status: number;
  remark: string | null;
}

export interface DictItemCreateRequest {
  label: string;
  value: string;
  sort: number;
  status: number;
  remark: string | null;
}

export interface DictItemUpdateRequest {
  label: string;
  value: string;
  sort: number;
  status: number;
  remark: string | null;
}

export interface DictItemOptionResponse {
  id: string;
  label: string;
  value: string;
  sort: number;
}

export interface LoginLogPageRequest {
  page: number;
  size: number;
  keyword?: string;
  result?: 'SUCCESS' | 'FAILED';
  startTime?: string;
  endTime?: string;
}

export interface LoginLogResponse {
  id: string;
  username: string;
  userId: string | null;
  loginResult: 'SUCCESS' | 'FAILED';
  failureReason: string | null;
  ip: string | null;
  userAgent: string | null;
  loginAt: string;
}

export interface OperationLogPageRequest {
  page: number;
  size: number;
  keyword?: string;
  module?: string;
  action?: string;
  traceId?: string;
  startTime?: string;
  endTime?: string;
}

export interface OperationLogResponse {
  id: string;
  traceId: string | null;
  userId: string | null;
  username: string | null;
  module: string;
  action: string;
  method: string;
  path: string;
  requestParams: string | null;
  responseCode: string | null;
  errorMessage: string | null;
  costMs: number;
  ip: string | null;
  userAgent: string | null;
  operationAt: string;
}
