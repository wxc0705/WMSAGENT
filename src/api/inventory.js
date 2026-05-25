import axios from '../utils/axios.js'

export const getInventoryList = (params) => {
  return axios.get('/inventory/list', { params }).then((response) => response.data)
}

export const getInventoryAlerts = (params) => {
  return axios.get('/inventory/alerts', { params }).then((response) => response.data)
}

export const getInventoryById = (id) => {
  return axios.get(`/inventory/get/${id}`).then((response) => response.data)
}

export const addInventory = (inventory) => {
  return axios.post('/inventory/add', inventory).then((response) => response.data)
}

export const updateInventory = (inventory) => {
  return axios.post('/inventory/update', inventory).then((response) => response.data)
}

export const deleteInventory = (id) => {
  return axios.delete(`/inventory/delete/${id}`).then((response) => response.data)
}
