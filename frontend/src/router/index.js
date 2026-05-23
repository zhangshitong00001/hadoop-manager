import { createRouter, createWebHistory } from 'vue-router'
import Login from '../views/Login.vue'
import MainLayout from '../views/MainLayout.vue'
import MonitorDashboard from '../views/MonitorDashboard.vue'
import ComponentDetail from '../views/ComponentDetail.vue'
import UserManagement from '../views/UserManagement.vue'
import AlertManagement from '../views/AlertManagement.vue'
import HiveMeta from '../views/HiveMeta.vue'
import ClusterNodes from '../views/ClusterNodes.vue'
import AuditLog from '../views/AuditLog.vue'

const routes = [
  { path: '/login', component: Login, meta: { requiresAuth: false } },
  { path: '/', component: MainLayout, meta: { requiresAuth: true },
    children: [
      { path: '', redirect: '/monitor' },
      { path: 'monitor', component: MonitorDashboard },
      { path: 'monitor/component/:id', component: ComponentDetail },
      { path: 'users', component: UserManagement },
      { path: 'alerts', component: AlertManagement },
      { path: 'hive', component: HiveMeta },
      { path: 'nodes', component: ClusterNodes },
      { path: 'audit', component: AuditLog },
    ]
  }
]

const router = createRouter({ history: createWebHistory(), routes })
router.beforeEach((to, from, next) => {
  const token = localStorage.getItem('token')
  if (to.meta.requiresAuth && !token) next('/login?redirect='+to.fullPath)
  else next()
})
export default router
