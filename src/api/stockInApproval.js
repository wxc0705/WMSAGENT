import axios from '../utils/axios.js'

export const getStockInApprovalList = () => {
  return axios.get('/stockIn/approval/list').then(response => response.data)
}

export const getStockInApprovalById = (id) => {
  return axios.get(`/stockIn/approval/get/${id}`).then(response => response.data)
}

export const getStockInApprovalByStockInId = (stockInId) => {
  return axios.get(`/stockIn/approval/getByStockInId/${stockInId}`).then(response => response.data)
}

export const addStockInApproval = (approval) => {
  return axios.post('/stockIn/approval/add', approval).then(response => response.data)
}

export const updateStockInApproval = (approval) => {
  return axios.post('/stockIn/approval/update', approval).then(response => response.data)
}

export const deleteStockInApproval = (id) => {
  return axios.delete(`/stockIn/approval/delete/${id}`).then(response => response.data)
}
