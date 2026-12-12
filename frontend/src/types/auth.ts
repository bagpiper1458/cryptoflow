export interface RegisterRequest {
  username: string
  password: string
}

export interface RegisterResponse {
  id: number
  username: string
  createdAt: string
}

export interface LoginRequest {
  username: string
  password: string
}

export interface LoginResponse {
  accessToken: string
  tokenType: string
  expiresIn: number
}