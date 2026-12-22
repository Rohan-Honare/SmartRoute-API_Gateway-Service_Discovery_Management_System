import { Route, Routes } from 'react-router-dom'
import ProtectedRoute from './routes/ProtectedRoute'
import AppLayout from './layouts/AppLayout'
import ToastContainer from './components/ToastContainer'
import Login from './pages/Login'
import Dashboard from './pages/Dashboard'
import ServiceRegistry from './pages/ServiceRegistry'
import ServiceMonitoring from './pages/ServiceMonitoring'
import GatewayMonitoring from './pages/GatewayMonitoring'
import Users from './pages/Users'
import Products from './pages/Products'
import Orders from './pages/Orders'
import Payments from './pages/Payments'
import RequestLogs from './pages/RequestLogs'
import Analytics from './pages/Analytics'
import Profile from './pages/Profile'
import NotFound from './pages/NotFound'

const ADMIN = ['ADMIN']

export default function App() {
  return (
    <>
      <Routes>
        <Route path="/login" element={<Login />} />
        <Route
          element={
            <ProtectedRoute>
              <AppLayout />
            </ProtectedRoute>
          }
        >
          <Route index element={<Dashboard />} />
          <Route path="services" element={<ProtectedRoute roles={ADMIN}><ServiceRegistry /></ProtectedRoute>} />
          <Route path="monitoring" element={<ProtectedRoute roles={ADMIN}><ServiceMonitoring /></ProtectedRoute>} />
          <Route path="gateway" element={<ProtectedRoute roles={ADMIN}><GatewayMonitoring /></ProtectedRoute>} />
          <Route path="users" element={<ProtectedRoute roles={ADMIN}><Users /></ProtectedRoute>} />
          <Route path="logs" element={<ProtectedRoute roles={ADMIN}><RequestLogs /></ProtectedRoute>} />
          <Route path="analytics" element={<ProtectedRoute roles={ADMIN}><Analytics /></ProtectedRoute>} />
          <Route path="products" element={<Products />} />
          <Route path="orders" element={<Orders />} />
          <Route path="payments" element={<Payments />} />
          <Route path="profile" element={<Profile />} />
          <Route path="*" element={<NotFound />} />
        </Route>
      </Routes>
      <ToastContainer />
    </>
  )
}
