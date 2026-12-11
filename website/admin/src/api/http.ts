const BASE = import.meta.env.VITE_API_BASE ?? ''
const ADMIN_BASE = (import.meta.env.BASE_URL || '/admin/').replace(/\/+$/, '')

export interface FieldErrorItem {
  field: string
  message: string
}

export class ApiError extends Error {
  status: number
  code: string
  requestId?: string
  fieldErrors?: FieldErrorItem[]

  constructor(status: number, code: string, message: string, requestId?: string, fieldErrors?: FieldErrorItem[]) {
    super(message)
    this.status = status
    this.code = code
    this.requestId = requestId
    this.fieldErrors = fieldErrors
  }
}

let csrfToken: string | null = null
let csrfInFlight: Promise<string> | null = null

export async function ensureCsrf(): Promise<string> {
  if (csrfToken) return csrfToken
  if (csrfInFlight) return csrfInFlight
  csrfInFlight = (async () => {
    const response = await fetch(`${BASE}/api/admin/auth/csrf`, {
      credentials: 'include',
      cache: 'no-store',
      headers: { Accept: 'application/json' },
    })
    const body = await response.json().catch(() => null)
    if (!response.ok || body?.code !== 'OK') {
      throw new ApiError(response.status, body?.code ?? 'CSRF_UNAVAILABLE', '无法获取请求令牌')
    }
    const token = body.data?.token ?? null
    if (!token) throw new ApiError(500, 'CSRF_UNAVAILABLE', '请求令牌为空')
    csrfToken = token
    return token
  })().finally(() => {
    csrfInFlight = null
  })
  return csrfInFlight
}

export function clearCsrf() {
  csrfToken = null
  csrfInFlight = null
}

interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'DELETE'
  body?: unknown
  form?: Record<string, string>
}

async function execFetch(path: string, method: string, options: RequestOptions): Promise<Response> {
  const headers: Record<string, string> = { Accept: 'application/json' }
  let payload: BodyInit | undefined

  if (options.form) {
    headers['Content-Type'] = 'application/x-www-form-urlencoded'
    payload = new URLSearchParams(options.form).toString()
  } else if (options.body !== undefined) {
    headers['Content-Type'] = 'application/json'
    payload = typeof options.body === 'string' ? options.body : JSON.stringify(options.body)
  }

  if (method !== 'GET') {
    headers['X-CSRF-TOKEN'] = await ensureCsrf()
  }

  return fetch(`${BASE}${path}`, {
    method,
    headers,
    body: payload,
    credentials: 'include',
    cache: 'no-store',
  })
}

export async function request<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const method = options.method ?? 'GET'
  let response = await execFetch(path, method, options)

  // 遇到 403 且为 CSRF 失效时，自动刷新令牌并静默重试一次
  if (response.status === 403 && method !== 'GET') {
    const cloneBody = await response.clone().json().catch(() => null)
    if (!cloneBody || cloneBody.code === 'CSRF_INVALID' || cloneBody.code === 'FORBIDDEN') {
      clearCsrf()
      if (cloneBody?.code === 'CSRF_INVALID') {
        response = await execFetch(path, method, options)
      }
    }
  }

  if (response.status === 401 || response.status === 403) {
    clearCsrf()
  }

  return handle<T>(response, path)
}

/** multipart 上传：浏览器自动设置 boundary，不能手动指定 Content-Type。 */
export async function upload<T>(path: string, formData: FormData): Promise<T> {
  const doUpload = async () =>
    fetch(`${BASE}${path}`, {
      method: 'POST',
      headers: { Accept: 'application/json', 'X-CSRF-TOKEN': await ensureCsrf() },
      body: formData,
      credentials: 'include',
      cache: 'no-store',
    })

  let response = await doUpload()
  if (response.status === 403) {
    const cloneBody = await response.clone().json().catch(() => null)
    clearCsrf()
    if (cloneBody?.code === 'CSRF_INVALID') {
      response = await doUpload()
    }
  }
  if (response.status === 401 || response.status === 403) {
    clearCsrf()
  }
  return handle<T>(response, path)
}

async function handle<T>(response: Response, path = ''): Promise<T> {
  const text = await response.text()
  let body: any = null
  try {
    body = text ? JSON.parse(text) : null
  } catch {
    throw new ApiError(response.status, 'BAD_RESPONSE', '服务返回了无法解析的内容')
  }

  if (!response.ok || body?.code !== 'OK') {
    if (
      response.status === 401 &&
      typeof window !== 'undefined' &&
      !path.includes('/api/admin/auth/me') &&
      !path.includes('/api/admin/auth/login') &&
      !window.location.pathname.endsWith('/login')
    ) {
      const stripPrefix = ADMIN_BASE && window.location.pathname.startsWith(ADMIN_BASE)
        ? window.location.pathname.slice(ADMIN_BASE.length) || '/'
        : window.location.pathname
      const currentPath = stripPrefix + window.location.search
      window.location.href = `${ADMIN_BASE}/login?redirect=${encodeURIComponent(currentPath)}`
    }
    throw new ApiError(
      response.status,
      body?.code ?? 'UNKNOWN',
      body?.message ?? `请求失败 (${response.status})`,
      body?.requestId,
      body?.fieldErrors,
    )
  }

  return body.data as T
}

export function get<T>(path: string): Promise<T> {
  return request<T>(path, { method: 'GET' })
}

export function post<T>(path: string, body?: unknown): Promise<T> {
  return request<T>(path, { method: 'POST', body })
}

export function put<T>(path: string, body?: unknown): Promise<T> {
  return request<T>(path, { method: 'PUT', body })
}

export function del<T>(path: string): Promise<T> {
  return request<T>(path, { method: 'DELETE' })
}
