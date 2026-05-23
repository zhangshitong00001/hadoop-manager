/**
 * 前端 API 封装
 * Axios + JWT Token 自动管理
 */
import axios from 'axios'

const api = axios.create({
  baseURL: '',  // 同源，无需前缀
  timeout: 30000,
  headers: { 'Content-Type': 'application/json' }
})

// 请求拦截器 — 自动附加 JWT Token
api.interceptors.request.use(config => {
  const token = localStorage.getItem('token')
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
}, error => Promise.reject(error))

// 响应拦截器 — 统一解包 + 错误处理
api.interceptors.response.use(
  response => {
    const data = response.data
    // 标准响应格式 { code, data, message }
    if (data.code !== undefined) {
      if (data.code === 200) {
        return data
      }
      return Promise.reject(new Error(data.message || '请求失败'))
    }
    // 非标准格式，直接返回
    return data
  },
  error => {
    if (error.response) {
      const { status, data } = error.response
      if (status === 401) {
        // Token 过期 — 清除并跳转到登录页
        localStorage.removeItem('token')
        window.location.href = '/login'
        return Promise.reject(new Error('登录已过期，请重新登录'))
      }
      if (status === 403) {
        return Promise.reject(new Error('权限不足，请联系管理员'))
      }
      if (status === 500) {
        return Promise.reject(new Error(data?.message || '服务器内部错误'))
      }
      return Promise.reject(new Error(data?.message || `请求失败 (${status})`))
    }
    if (error.code === 'ECONNABORTED') {
      return Promise.reject(new Error('请求超时，请检查网络'))
    }
    return Promise.reject(new Error('网络连接失败，请检查服务是否运行'))
  }
)

export default api
