const TOKEN_KEY = 'fy_token'

function getToken() {
  return localStorage.getItem(TOKEN_KEY) || ''
}

/**
 * 流式对话：/chat 是 POST + SSE，EventSource 不支持 POST，
 * 因此用 fetch + ReadableStream 手工解析 SSE，避免引入额外依赖。
 *
 * @param {object} options
 * @param {string} options.question 用户问题
 * @param {string} options.sessionId 会话 ID
 * @param {(event: {eventType:number, eventData:any}) => void} options.onEvent 事件回调
 * @param {AbortSignal} options.signal 用于「停止生成」
 */
export async function streamChat({ question, sessionId, onEvent, signal }) {
  const token = getToken()
  const response = await fetch('/chat', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: JSON.stringify({ question, sessionId }),
    signal,
  })
  if (!response.ok) {
    throw new Error(`对话服务异常（HTTP ${response.status}）`)
  }
  if (!response.body) {
    throw new Error('当前浏览器不支持流式响应')
  }

  const reader = response.body.getReader()
  const decoder = new TextDecoder('utf-8')
  let buffer = ''

  while (true) {
    const { value, done } = await reader.read()
    if (done) break
    buffer += decoder.decode(value, { stream: true }).replace(/\r\n/g, '\n')
    let index
    while ((index = buffer.indexOf('\n\n')) >= 0) {
      const chunk = buffer.slice(0, index)
      buffer = buffer.slice(index + 2)
      emitChunk(chunk, onEvent)
    }
  }
  buffer += decoder.decode()
  if (buffer.trim()) emitChunk(buffer, onEvent)
}

function emitChunk(chunk, onEvent) {
  const lines = chunk.split('\n').filter(line => line.startsWith('data:'))
  if (lines.length === 0) return
  const payload = lines.map(line => line.slice(5).trim()).join('\n')
  if (!payload) return
  try {
    onEvent(JSON.parse(payload))
  } catch (e) {
    // 心跳或非 JSON 数据，忽略
  }
}

/**
 * 停止生成：只停止自己的会话，服务端按 userId + sessionId 记录状态
 */
export function stopChat(sessionId) {
  const token = getToken()
  return fetch(`/chat/stop?sessionId=${encodeURIComponent(sessionId)}`, {
    method: 'POST',
    headers: token ? { Authorization: `Bearer ${token}` } : {},
  })
}

/**
 * 确认执行写操作：令牌一次有效，动作与参数由服务端还原
 */
export async function confirmAction(confirmToken) {
  const token = getToken()
  const response = await fetch('/chat/confirm', {
    method: 'POST',
    headers: {
      'Content-Type': 'application/json',
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: JSON.stringify({ confirmToken }),
  })
  const payload = await response.json().catch(() => ({}))
  if (!response.ok || payload.code !== 200) {
    throw new Error(payload.message || `确认失败（HTTP ${response.status}）`)
  }
  return payload.data
}
