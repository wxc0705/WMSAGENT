import axios from '../utils/axios.js'

export const getSystemSettings = () => {
  return axios.get('/system/setting/list').then(response => response.data)
}

export const getSystemSettingById = (id) => {
  return axios.get(`/system/setting/get/${id}`).then(response => response.data)
}

export const getSystemSettingByKey = (key) => {
  return axios.get(`/system/setting/getByKey/${key}`).then(response => response.data)
}

export const addSystemSetting = (setting) => {
  return axios.post('/system/setting/add', setting).then(response => response.data)
}

export const updateSystemSetting = (setting) => {
  return axios.post('/system/setting/update', setting).then(response => response.data)
}

export const deleteSystemSetting = (id) => {
  return axios.delete(`/system/setting/delete/${id}`).then(response => response.data)
}
