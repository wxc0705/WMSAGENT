import axios from '../utils/axios.js'
import { removeEmptyParams } from '../utils/requestParams.js'

export const getPurchaseOrderList = (params = {}) => {
  const query = removeEmptyParams(params)
  return axios.get('/purchase/list', { params: query }).then(response => response.data)
}

export const getPurchaseOrderById = (id) => {
  return axios.get(`/purchase/get/${id}`).then(response => response.data)
}

export const addPurchaseOrder = (data) => {
  return axios.post('/purchase/add', data).then(response => response.data)
}

export const updatePurchaseOrder = (data) => {
  return axios.post('/purchase/update', data).then(response => response.data)
}

export const auditPurchaseOrder = (id, data) => {
  return axios.post(`/purchase/audit/${id}`, data).then(response => response.data)
}

export const deletePurchaseOrder = (id) => {
  return axios.delete(`/purchase/delete/${id}`).then(response => response.data)
}
