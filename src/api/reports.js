import axios from '../utils/axios.js'
import { unwrapResult } from '../utils/apiResult.js'

const unwrapData = (response) => unwrapResult(response, [])

export const getTrendData = (startDate, endDate) => {
  return axios.get('/reports/trend', {
    params: { startDate, endDate }
  }).then(unwrapData)
}

export const getCategoryData = () => {
  return axios.get('/reports/category').then(unwrapData)
}

export const getWarehouseFlowData = (startDate, endDate) => {
  return axios.get('/reports/warehouse-flow', {
    params: { startDate, endDate }
  }).then(unwrapData)
}

export const getProductFlowData = (startDate, endDate) => {
  return axios.get('/reports/product', {
    params: { startDate, endDate }
  }).then(unwrapData)
}

export const getSupplierData = () => {
  return axios.get('/reports/supplier').then(unwrapData)
}
