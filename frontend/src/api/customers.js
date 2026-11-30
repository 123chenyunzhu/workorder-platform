import http from './http'

export const listCustomers = (params) => http.get('/customers', { params })
export const createCustomer = (payload) => http.post('/customers', payload)
export const updateCustomer = (id, payload) => http.put(`/customers/${id}`, payload)
