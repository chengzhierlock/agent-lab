async function request(path, options) {
  const res = await fetch(`/api${path}`, options)
  const text = await res.text()
  let data = null
  try {
    data = text ? JSON.parse(text) : null
  } catch {
    data = text
  }
  if (!res.ok) {
    const message = data && typeof data === 'object' ? (data.message || data.error) : data
    throw new Error(message || `请求失败（HTTP ${res.status}）`)
  }
  return data
}

export function createKb(name, description) {
  const params = new URLSearchParams({ name })
  if (description) params.set('description', description)
  return request(`/kb?${params.toString()}`, { method: 'POST' })
}

export function upload(kbId, docName, content) {
  return request(`/kb/${encodeURIComponent(kbId)}/upload`, {
    method: 'POST',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify({ docName, content })
  })
}
