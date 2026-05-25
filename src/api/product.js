import axios from '../utils/axios.js'
import { buildSearchListParams } from '../utils/requestParams.js'

export const getProductList = (filtersOrSearch = {}) => {
  const params = buildSearchListParams(filtersOrSearch)
  return axios.get('/product/list', { params }).then((response) => response.data)
}

export const getProductById = (id) => {
  return axios.get(`/product/get/${id}`).then((response) => response.data)
}

export const addProduct = (product) => {
  return axios.post('/product/add', product).then((response) => response.data)
}

export const updateProduct = (product) => {
  return axios.post('/product/update', product).then((response) => response.data)
}

export const deleteProduct = (id) => {
  return axios.delete(`/product/delete/${id}`).then((response) => response.data)
}
