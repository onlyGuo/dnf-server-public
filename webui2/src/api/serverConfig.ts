import Request from './Request'

export interface ServerRestartSummary {
  restarted?: string[]
  failed?: { process: string; message: string }[]
  runningCount?: number
}

export interface ServerConfigState {
  maxLevel: number
  defaultMaxLevel: number
  minLevel: number
  maxSupportedLevel: number
  updatedAt: string
  binaryPath: string
  binaryAvailable: boolean
  binaryMaxLevel: number | null
  binarySha256: string | null
  binaryError: string | null
  dataBinaryPath: string
  dataBinaryAvailable: boolean
  dataBinaryMaxLevel: number | null
  dataBinarySha256: string | null
  dataBinaryError: string | null
  inSync: boolean
  restart?: ServerRestartSummary
}

export async function getServerConfig(): Promise<ServerConfigState> {
  const res = await Request.get<ServerConfigState>('/api/v1/admin/server-config')
  return res.data
}

export async function updateServerMaxLevel(
  maxLevel: number,
  restartChannels = true
): Promise<ServerConfigState> {
  const res = await Request.put<ServerConfigState>(
    '/api/v1/admin/server-config/max-level',
    { maxLevel, restartChannels },
    { timeout: 120000 }
  )
  return res.data
}
