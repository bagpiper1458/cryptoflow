export interface EncryptRequest {
  keyBase64: string
  plaintextBase64: string
  aadBase64: string
}

export interface EncryptResponse {
  payloadBase64: string
}

export interface DecryptRequest {
  keyBase64: string
  payloadBase64: string
  aadBase64: string
}

export interface DecryptResponse {
  plaintextBase64: string
}

export type OperationType = 'ENCRYPT' | 'DECRYPT'

export interface OperationResponse {
  id: number
  operationType: OperationType
  createdAt: string
}

export interface OperationHistoryResponse {
  operations: OperationResponse[]
  page: number
  size: number
  totalElements: number
  totalPages: number
  hasNext: boolean
}

export interface OperationStatisticsResponse {
  totalOperations: number
  encryptionCount: number
  decryptionCount: number
}

export interface OperationHistoryParams {
  page?: number
  size?: number
}