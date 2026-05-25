import axios from '../utils/axios.js'
import { removeEmptyParams } from '../utils/requestParams.js'

export const getStockOutList = (params = {}) => {
  const query = removeEmptyParams(params)
  return axios.get('/stockOut/list', { params: query }).then(response => response.data)
}

export const createStockOut = (data) => {
  return axios.post('/stockOut/create', data).then(response => response.data)
}

export const confirmStockOut = (id) => {
  return axios.post(`/stockOut/confirm/${id}`).then(response => response.data)
}
