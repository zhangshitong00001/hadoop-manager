<template>
  <div style="display:none"></div>
</template>

<script setup>
import { onMounted, onUnmounted } from 'vue'
import { useRouter } from 'vue-router'

const IDLE_TIMEOUT = 10 * 60 * 1000  // 10 分钟
let timer = null

const router = useRouter()

function resetTimer() {
  if (timer) clearTimeout(timer)
  timer = setTimeout(logout, IDLE_TIMEOUT)
}

function logout() {
  const token = localStorage.getItem('token')
  if (token) {
    // 调用后端登出（可选，Redis 黑名单）
    fetch('/api/auth/logout', {
      method: 'POST',
      headers: { 'Authorization': 'Bearer ' + token, 'Content-Type': 'application/json' }
    }).catch(() => {})
    localStorage.removeItem('token')
  }
  router.push('/login')
}

const events = ['mousedown', 'mousemove', 'keydown', 'scroll', 'touchstart', 'click']

onMounted(() => {
  // 仅登录页面不启动空闲检测
  if (window.location.pathname === '/login') return
  events.forEach(e => document.addEventListener(e, resetTimer))
  resetTimer()
})

onUnmounted(() => {
  events.forEach(e => document.removeEventListener(e, resetTimer))
  if (timer) clearTimeout(timer)
})
</script>
