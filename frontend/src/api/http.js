import axios from 'axios'
import { ElMessage } from 'element-plus'
import router from '../router'

// 本地开发走 vite 代理（/api），独立部署时用 VITE_API_BASE 指向后端完整地址
const http = axios.create({ baseURL: import.meta.env.VITE_API_BASE || '/api', timeout: 20000 })

http.interceptors.request.use((config) => {
  const token = localStorage.getItem('wo_token')
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

http.interceptors.response.use(
  (response) => {
    if (response.config.responseType === 'blob') {
      return response
    }
    const body = response.data
    if (body && body.code === 0) {
      return body.data
    }
    ElMessage.error(body?.message || '请求失败')
    return Promise.reject(new Error(body?.message || '请求失败'))
  },
  (error) => {
    const status = error.response?.status
    const body = error.response?.data
    if (status === 401) {
      localStorage.removeItem('wo_token')
      localStorage.removeItem('wo_user')
      if (router.currentRoute.value.name !== 'login') {
        router.push({ name: 'login' })
      }
      ElMessage.error('登录已过期，请重新登录')
    } else if (status === 403) {
      ElMessage.error(body?.message || '没有权限执行该操作')
    } else if (status === 400) {
      const firstFieldError = body?.data ? Object.values(body.data)[0] : null
      ElMessage.error(firstFieldError || body?.message || '参数不正确')
    } else if (status === 409) {
      ElMessage.error(body?.message || '数据已被修改，请刷新')
    } else {
      ElMessage.error(body?.message || '服务异常，请稍后再试')
    }
    return Promise.reject(error)
  }
)

export default http
