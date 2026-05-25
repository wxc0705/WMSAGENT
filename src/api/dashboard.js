import axios from '../utils/axios.js'
import { unwrapResult } from '../utils/apiResult.js'

export const getDashboardData = () => {
  return axios.get('/dashboard/data').then(response => unwrapResult(response, {}))
}
