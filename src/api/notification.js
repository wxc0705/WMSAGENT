import axios from '../utils/axios.js'
import { unwrapResult } from '../utils/apiResult.js'

export const getUnreadNotifications = (limit = 20) => {
  return axios.get('/notifications/unread', { params: { limit } }).then(response => unwrapResult(response, []))
}

export const getRecentNotifications = (limit = 30) => {
  return axios.get('/notifications/recent', { params: { limit } }).then(response => unwrapResult(response, []))
}

export const getUnreadNotificationCount = () => {
  return axios.get('/notifications/unread-count').then(response => unwrapResult(response, 0))
}

export const markNotificationRead = (id) => {
  return axios.post(`/notifications/read/${id}`).then(response => response.data)
}

export const markNotificationsRead = (ids) => {
  return axios.post('/notifications/read', { ids }).then(response => response.data)
}

export const markAllNotificationsRead = () => {
  return axios.post('/notifications/read-all').then(response => response.data)
}
