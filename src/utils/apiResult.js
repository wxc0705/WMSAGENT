export function unwrapResult(response, fallback = null) {
  if (isBackendResult(response)) {
    return response.data ?? fallback
  }

  if (response && typeof response === 'object' && isBackendResult(response.data)) {
    return response.data.data ?? fallback
  }

  if (response && typeof response === 'object' && 'data' in response) {
    return response.data ?? fallback
  }

  return response ?? fallback
}

export function unwrapList(response) {
  const data = unwrapResult(response, [])
  return Array.isArray(data) ? data : []
}

export function unwrapHttpResponse(response) {
  return response?.data ?? response
}

function isBackendResult(value) {
  return Boolean(
    value
    && typeof value === 'object'
    && typeof value.code === 'number'
    && 'data' in value,
  )
}
