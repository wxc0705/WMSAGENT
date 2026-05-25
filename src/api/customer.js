import axios from '../utils/axios.js'
import { buildSearchListParams } from '../utils/requestParams.js'


export const getCustomerList = (filtersOrSearch = {}, status) => {
  const params = buildSearchListParams(filtersOrSearch, { status })
  return axios.get('/customer/list', { params }).then((response) => response.data)
}

export const getCustomerById = (id) => {
  return axios.get(`/customer/get/${id}`).then((response) => response.data)
}

export const addCustomer = (customer) => {
  return axios.post('/customer/add', customer).then((response) => response.data)
}

export const updateCustomer = (customer) => {
  return axios.post('/customer/update', customer).then((response) => response.data)
}

export const deleteCustomer = (id) => {
  return axios.delete(`/customer/delete/${id}`).then((response) => response.data)
}
