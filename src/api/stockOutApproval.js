import axios from '../utils/axios.js'

export const getStockOutApprovalList = () => {
  return axios.get('/stockOut/approval/list').then(response => response.data)
}

export const getStockOutApprovalById = (id) => {
  return axios.get(`/stockOut/approval/get/${id}`).then(response => response.data)
}

export const getStockOutApprovalByStockOutId = (stockOutId) => {
  return axios.get(`/stockOut/approval/getByStockOutId/${stockOutId}`).then(response => response.data)
}

export const addStockOutApproval = (approval) => {
  return axios.post('/stockOut/approval/add', approval).then(response => response.data)
}

export const updateStockOutApproval = (approval) => {
  return axios.post('/stockOut/approval/update', approval).then(response => response.data)
}

export const deleteStockOutApproval = (id) => {
  return axios.delete(`/stockOut/approval/delete/${id}`).then(response => response.data)
}
