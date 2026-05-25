import axios from '../utils/axios.js'
import { removeEmptyParams } from '../utils/requestParams.js'

export const getStockInList = (params = {}) => {
  const query = removeEmptyParams(params)
  return axios.get('/stockIn/list', { params: query }).then(response => response.data)
}

export const createStockIn = (data) => {
  return axios.post('/stockIn/create', data).then(response => response.data)
}

export const confirmStockIn = (id) => {
  return axios.post(`/stockIn/confirm/${id}`).then(response => response.data)
}
