import { beforeEach, describe, expect, it, vi } from 'vitest'

vi.mock('@/shared/api/refreshCoordinator.js', () => ({
  createRefreshCoordinator: () => ({
    refresh: vi.fn(),
    onRemoteToken: vi.fn(),
    onRemoteLogout: vi.fn(),
    announceLogout: vi.fn(),
  }),
}))

const { default: api, coordinator, configureSessionHooks } = await import('@/shared/api/http.js')
const { accessToken } = await import('@/shared/api/session.js')

const reply = (status, config, data = {}) => ({ status, data, headers: {}, config, statusText: '' })

describe('api', () => {
  const lost = vi.fn()

  beforeEach(() => {
    accessToken.value = null
    lost.mockReset()
    coordinator.refresh.mockReset()
    configureSessionHooks({ lost })
  })

  it('sends the in-memory access token and never reads localStorage for it', async () => {
    accessToken.value = 'abc'
    let seen
    api.defaults.adapter = async (config) => {
      seen = config.headers.Authorization
      return reply(200, config)
    }

    await api.get('/threads')

    expect(seen).toBe('Bearer abc')
    expect(localStorage.getItem('token')).toBeNull()
  })

  it('on 401 refreshes once and retries the original request with the new token', async () => {
    accessToken.value = 'old'
    coordinator.refresh.mockResolvedValue('new')
    const calls = []
    api.defaults.adapter = async (config) => {
      calls.push(config.headers.Authorization)
      return calls.length === 1
        ? Promise.reject(Object.assign(new Error('401'), { config, response: reply(401, config) }))
        : reply(200, config, { ok: true })
    }

    const response = await api.get('/threads')

    expect(response.data).toEqual({ ok: true })
    expect(calls).toEqual(['Bearer old', 'Bearer new'])
    expect(coordinator.refresh).toHaveBeenCalledTimes(1)
  })

  it('does not try to refresh when login itself returns 401', async () => {
    api.defaults.adapter = async (config) =>
      Promise.reject(Object.assign(new Error('401'), { config, response: reply(401, config) }))

    await expect(api.post('/auth/login', {})).rejects.toThrow('401')
    expect(coordinator.refresh).not.toHaveBeenCalled()
  })

  it('drops the session and reports it lost when refresh fails', async () => {
    accessToken.value = 'old'
    coordinator.refresh.mockRejectedValue(new Error('revoked'))
    api.defaults.adapter = async (config) =>
      Promise.reject(Object.assign(new Error('401'), { config, response: reply(401, config) }))

    await expect(api.get('/threads')).rejects.toThrow('401')

    expect(accessToken.value).toBeNull()
    expect(lost).toHaveBeenCalledOnce()
  })
})
