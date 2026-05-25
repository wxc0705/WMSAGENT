export const removeEmptyParams = (params = {}) => {
  const normalized = { ...params }

  Object.keys(normalized).forEach((key) => {
    if (normalized[key] === undefined || normalized[key] === null || normalized[key] === '') {
      delete normalized[key]
    }
  })

  return normalized
}

export const buildLegacyListParams = (filtersOrLegacyValue = {}, legacyKey, extraParams = {}) => {
  const hasObjectParams = filtersOrLegacyValue !== null && typeof filtersOrLegacyValue === 'object'
  const params = hasObjectParams
    ? { ...filtersOrLegacyValue }
    : {}

  if (!hasObjectParams && filtersOrLegacyValue) {
    params[legacyKey] = filtersOrLegacyValue
  }

  return removeEmptyParams({ ...params, ...extraParams })
}

export const buildSearchListParams = (filtersOrSearch = {}, extraParams = {}) => {
  return buildLegacyListParams(filtersOrSearch, 'search', extraParams)
}
