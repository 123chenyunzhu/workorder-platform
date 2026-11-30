import { createRouter, createWebHistory } from 'vue-router'
import AppLayout from '../layouts/AppLayout.vue'

const routes = [
  {
    path: '/login',
    name: 'login',
    component: () => import('../views/LoginView.vue')
  },
  {
    path: '/',
    component: AppLayout,
    redirect: '/tickets',
    meta: { requiresAuth: true },
    children: [
      {
        path: 'tickets',
        name: 'tickets',
        component: () => import('../views/TicketListView.vue')
      },
      {
        path: 'tickets/:id',
        name: 'ticket-detail',
        component: () => import('../views/TicketDetailView.vue')
      },
      {
        path: 'customers',
        name: 'customers',
        component: () => import('../views/CustomerView.vue')
      },
      {
        path: 'users',
        name: 'users',
        component: () => import('../views/UserView.vue'),
        meta: { adminOnly: true }
      }
    ]
  },
  { path: '/:pathMatch(.*)*', redirect: '/tickets' }
]

const router = createRouter({
  history: createWebHistory(),
  routes
})

router.beforeEach((to) => {
  const token = localStorage.getItem('wo_token')
  const user = JSON.parse(localStorage.getItem('wo_user') || 'null')

  if (to.meta.requiresAuth && !token) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }
  if (to.name === 'login' && token) {
    return { name: 'tickets' }
  }
  if (to.meta.adminOnly && user?.role !== 'ADMIN') {
    return { name: 'tickets' }
  }
  return true
})

export default router
