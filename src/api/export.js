import axios from '../utils/axios.js'
import { removeEmptyParams } from '../utils/requestParams.js'

export const exportExcel = (type, params = {}) => {
  return axios.get(`/export/${type}`, {
    params: removeEmptyParams(params),
    responseType: 'blob',
    timeout: 60000
  })
}
