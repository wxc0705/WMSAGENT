import axios from '../utils/axios.js'
import { unwrapHttpResponse } from '../utils/apiResult.js'

export const login = (data) => {
  return axios.post('/user/login', data).then(unwrapHttpResponse)
}

export const getUserInfo = () => {
  return axios.get('/user/info').then(unwrapHttpResponse)
}

export const getUserList = () => {
  return axios.get('/user/list').then(unwrapHttpResponse)
}

export const addUser = (data) => {
  return axios.post('/user/add', data).then(unwrapHttpResponse)
}

export const updateUser = (data) => {
  return axios.put('/user/update', data).then(unwrapHttpResponse)
}

export const updateUserStatus = (id, status) => {
  return axios.put(`/user/${id}/status`, null, { params: { status } }).then(unwrapHttpResponse)
}

export const logout = () => {
  return axios.post('/user/logout').then(unwrapHttpResponse)
}
