import axios from '../utils/axios.js'
import { buildSearchListParams } from '../utils/requestParams.js'

export const getSupplierList = (filtersOrSearch = {}, status) => {
  const params = buildSearchListParams(filtersOrSearch, { status })
  return axios.get('/supplier/list', { params }).then((response) => response.data)
}

export const getSupplierById = (id) => {
  return axios.get(`/supplier/get/${id}`).then((response) => response.data)
}

export const addSupplier = (supplier) => {
  return axios.post('/supplier/add', supplier).then((response) => response.data)
}

export const updateSupplier = (supplier) => {
  return axios.post('/supplier/update', supplier).then((response) => response.data)
}

export const deleteSupplier = (id) => {
  return axios.delete(`/supplier/delete/${id}`).then((response) => response.data)
}
