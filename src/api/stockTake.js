import axios from '../utils/axios.js'
import { removeEmptyParams } from '../utils/requestParams.js'

export const getStockTakeList = (params = {}) => {
  const query = removeEmptyParams(params)
  return axios.get('/stockTake/list', { params: query }).then(response => response.data)
}

export const createStockTake = (data) => {
  return axios.post('/stockTake/create', data).then(response => response.data)
}

export const updateStockTakeItem = (data) => {
  return axios.post('/stockTake/updateItem', data).then(response => response.data)
}

export const finishStockTake = (id) => {
  return axios.post(`/stockTake/finish/${id}`).then(response => response.data)
}
