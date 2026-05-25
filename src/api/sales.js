import axios from '../utils/axios.js'
import { removeEmptyParams } from '../utils/requestParams.js'

export const getSalesOrderList = (params = {}) => {
  const query = removeEmptyParams(params)
  return axios.get('/sales/list', { params: query }).then(response => response.data)
}

export const getSalesOrderById = (id) => {
  return axios.get(`/sales/get/${id}`).then(response => response.data)
}

export const addSalesOrder = (data) => {
  return axios.post('/sales/add', data).then(response => response.data)
}

export const updateSalesOrder = (data) => {
  return axios.post('/sales/update', data).then(response => response.data)
}

export const auditSalesOrder = (id, data) => {
  return axios.post(`/sales/audit/${id}`, data).then(response => response.data)
}

export const deleteSalesOrder = (id) => {
  return axios.delete(`/sales/delete/${id}`).then(response => response.data)
}
