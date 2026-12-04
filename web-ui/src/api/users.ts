/*
 * Copyright (c) 2026 Vivek Umrao.
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

import { apiClient } from './client';
import {
  User,
  CreateUserRequest,
  UpdateUserRequest,
  UserProfile,
  UpdateProfileRequest,
  ChangePasswordRequest,
  RoleEntity
} from './types';

export const getUsers = async (): Promise<User[]> => {
  const response = await apiClient.get<User[]>('/api/v1/admin/users');
  return response.data;
};

export const createUser = async (request: CreateUserRequest): Promise<User> => {
  const response = await apiClient.post<User>('/api/v1/admin/users', request);
  return response.data;
};

export const updateUser = async (id: number, request: UpdateUserRequest): Promise<User> => {
  const response = await apiClient.put<User>(`/api/v1/admin/users/${id}`, request);
  return response.data;
};

export const updateUserStatus = async (id: number, enabled: boolean): Promise<User> => {
  const response = await apiClient.put<User>(`/api/v1/admin/users/${id}/status`, null, {
    params: { enabled }
  });
  return response.data;
};

export const updateUserRoles = async (id: number, roles: string[]): Promise<User> => {
  const response = await apiClient.put<User>(`/api/v1/admin/users/${id}/roles`, roles);
  return response.data;
};

export const getRoles = async (): Promise<RoleEntity[]> => {
  const response = await apiClient.get<RoleEntity[]>('/api/v1/admin/roles');
  return response.data;
};

export const getMyProfile = async (): Promise<UserProfile> => {
  const response = await apiClient.get<UserProfile>('/api/v1/user/profile');
  return response.data;
};

export const updateMyProfile = async (request: UpdateProfileRequest): Promise<UserProfile> => {
  const response = await apiClient.put<UserProfile>('/api/v1/user/profile', request);
  return response.data;
};

export const updateMyPassword = async (request: ChangePasswordRequest): Promise<void> => {
  await apiClient.put<void>('/api/v1/user/profile/password', request);
};
