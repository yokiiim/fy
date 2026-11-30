const TOKEN_KEY = 'fy_token'

/**
 * 通用 SSE 订阅：EventSource 无法携带 Authorization，改用 fetch + ReadableStream 手工解析。
 * 断线后自动重连，直到调用返回值的 close()。
 *
 * @param {string} url 接口地址（相对路径走 vite 代理）
 * @param {object} options
 * @param {(chunk: {event: string, data: any}) => void} options.onEvent 事件回调
 * @param {(error: Error) => void} options.onError 连接异常回调
 * @param {number} options.retryDelay 重连间隔（毫秒）
 * @returns {{close: () => void}}
 */
export function openSse(url, { onEvent, onError, retryDelay = 5000 } = {}) {
  let controller = null
  let timer = null
  let closed = false

  async function connect() {
    if (closed) return
    controller = new AbortController()
    try {
      const token = localStorage.getItem(TOKEN_KEY) || ''
      const response = await fetch(url, {
        headers: {
          Accept: 'text/event-stream',
          ...(token ? { Authorization: `Bearer ${token}` } : {}),
        },
        signal: controller.signal,
      })
      if (!response.ok || !response.body) {
        const error = new Error(`SSE 连接失败（HTTP ${response.status}）`)
        // 登录失效时重试没有意义，交给拦截器/登录页处理
        error.fatal = response.status === 401 || response.status === 403
        throw error
      }
      const reader = response.body.getReader()
      const decoder = new TextDecoder('utf-8')
      let buffer = ''
      while (!closed) {
        const { value, done } = await reader.read()
        if (done) break
        buffer += decoder.decode(value, { stream: true }).replace(/\r\n/g, '\n')
        let index
        while ((index = buffer.indexOf('\n\n')) >= 0) {
          const chunk = buffer.slice(0, index)
          buffer = buffer.slice(index + 2)
          emit(chunk, onEvent)
        }
      }
    } catch (e) {
      if (closed || e.name === 'AbortError') return
      if (onError) onError(e)
      if (e.fatal) return
    }
    if (!closed) {
      timer = setTimeout(connect, retryDelay)
    }
  }

  connect()

  return {
    close() {
      closed = true
      if (timer) clearTimeout(timer)
      if (controller) controller.abort()
    },
  }
}

function emit(chunk, onEvent) {
  let eventName = 'message'
  const dataLines = []
  for (const line of chunk.split('\n')) {
    if (line.startsWith(':')) continue
    if (line.startsWith('event:')) {
      eventName = line.slice(6).trim()
    } else if (line.startsWith('data:')) {
      dataLines.push(line.slice(5).trim())
    }
  }
  if (dataLines.length === 0) return
  const payload = dataLines.join('\n')
  let data = payload
  try {
    data = JSON.parse(payload)
  } catch (e) {
    // 非 JSON 数据原样透传
  }
  if (onEvent) onEvent({ event: eventName, data })
}
