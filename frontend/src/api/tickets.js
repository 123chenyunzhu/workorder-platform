import http from './http'

export const pageTickets = (params) => http.get('/tickets', { params })
export const getTicket = (id) => http.get(`/tickets/${id}`)
export const createTicket = (payload) => http.post('/tickets', payload)
export const assignTicket = (id, payload) => http.post(`/tickets/${id}/assign`, payload)
export const transitionTicket = (id, payload) => http.post(`/tickets/${id}/transitions`, payload)
export const commentTicket = (id, payload) => http.post(`/tickets/${id}/comments`, payload)
export const exportTickets = (params) => http.get('/tickets/export', { params, responseType: 'blob' })
