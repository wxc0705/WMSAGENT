import axios from '../utils/axios.js'
import { buildSearchListParams } from '../utils/requestParams.js'

export const getWarehouseList = (filtersOrSearch = {}, status) => {
  const params = buildSearchListParams(filtersOrSearch, { status })
  return axios.get('/warehouse/list', { params }).then((response) => response.data)
}

export const getWarehouseById = (id) => {
  return axios.get(`/warehouse/get/${id}`).then((response) => response.data)
}

export const addWarehouse = (warehouse) => {
  return axios.post('/warehouse/add', warehouse).then((response) => response.data)
}

export const updateWarehouse = (warehouse) => {
  return axios.post('/warehouse/update', warehouse).then((response) => response.data)
}

export const deleteWarehouse = (id) => {
  return axios.delete(`/warehouse/delete/${id}`).then((response) => response.data)
}
