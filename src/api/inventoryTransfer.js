import axios from '../utils/axios.js'
import { removeEmptyParams } from '../utils/requestParams.js'

export const getInventoryTransferList = (params = {}) => {
  const query = removeEmptyParams(params)
  return axios.get('/inventory/transfer/list', { params: query }).then(response => response.data)
}

export const getInventoryTransferById = (id) => {
  return axios.get(`/inventory/transfer/get/${id}`).then(response => response.data)
}

export const createInventoryTransfer = (data) => {
  return axios.post('/inventory/transfer/add', data).then(response => response.data)
}

export const requestSalesInventoryTransfer = (data) => {
  return axios.post('/inventory/transfer/request-sales', data).then(response => response.data)
}

export const updateInventoryTransfer = (data) => {
  return axios.post('/inventory/transfer/update', data).then(response => response.data)
}

export const finishInventoryTransfer = (id) => {
  return axios.post(`/inventory/transfer/finish/${id}`).then(response => response.data)
}

export const deleteInventoryTransfer = (id) => {
  return axios.delete(`/inventory/transfer/delete/${id}`).then(response => response.data)
}
