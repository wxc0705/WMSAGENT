import axios from '../utils/axios.js'
import { buildLegacyListParams } from '../utils/requestParams.js'

export const getLocationList = (filtersOrWarehouse = {}, search) => {
  const params = buildLegacyListParams(filtersOrWarehouse, 'warehouseId', { search })
  return axios.get('/location/list', { params }).then((response) => response.data)
}

export const getLocationById = (id) => {
  return axios.get(`/location/get/${id}`).then((response) => response.data)
}

export const addLocation = (location) => {
  return axios.post('/location/add', location).then((response) => response.data)
}

export const updateLocation = (location) => {
  return axios.post('/location/update', location).then((response) => response.data)
}

export const deleteLocation = (id) => {
  return axios.delete(`/location/delete/${id}`).then((response) => response.data)
}
