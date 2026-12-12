import apiClient from './client'

import type { UserProfileResponse } from '../types/user'

export async function getProfile(
  accessToken: string,
): Promise<UserProfileResponse> {
  const response = await apiClient.get<UserProfileResponse>(
    '/users/me',
    {
      headers: {
        Authorization: `Bearer ${accessToken}`,
      },
    },
  )

  return response.data
}