import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom'
import Navbar from './components/Navbar'
import RutaProtegida from './components/RutaProtegida'
import { AuthProvider } from './context/AuthProvider'
import { ThemeProvider } from './context/ThemeProvider'
import { useAuth } from './context/auth-context'
import AuditoriaPage from './pages/AuditoriaPage'
import ClientesPage from './pages/ClientesPage'
import CostosPage from './pages/CostosPage'
import CajaPage from './pages/CajaPage'
import CajaHistorialPage from './pages/CajaHistorialPage'
import CajaRevisionPage from './pages/CajaRevisionPage'
import IncidenciasPage from './pages/IncidenciasPage'
import IngresosMercaderiaPage from './pages/IngresosMercaderiaPage'
import InsumosPage from './pages/InsumosPage'
import LoginPage from './pages/LoginPage'
import PreciosTipoClientePage from './pages/PreciosTipoClientePage'
import ProductosPage from './pages/ProductosPage'
import StockInsumosPage from './pages/StockInsumosPage'
import StockProductosPage from './pages/StockProductosPage'
import ProveedoresPage from './pages/ProveedoresPage'
import ReporteVentasPorPeriodoPage from './pages/ReporteVentasPorPeriodoPage'
import ReporteVentasPorProductoPage from './pages/ReporteVentasPorProductoPage'
import ReporteVentasPorClientePage from './pages/ReporteVentasPorClientePage'
import ReporteVentasPorVendedorPage from './pages/ReporteVentasPorVendedorPage'
import ReporteComparacionEstacionalPage from './pages/ReporteComparacionEstacionalPage'
import ReporteCierresCajaPage from './pages/ReporteCierresCajaPage'
import ReporteStockActualPage from './pages/ReporteStockActualPage'
import ReporteMovimientosStockPage from './pages/ReporteMovimientosStockPage'
import ReporteIncidenciasDescartesPage from './pages/ReporteIncidenciasDescartesPage'
import ReporteCostosPorTipoPage from './pages/ReporteCostosPorTipoPage'
import ReporteResultadoPeriodoPage from './pages/ReporteResultadoPeriodoPage'
import UsuariosPage from './pages/UsuariosPage'
import VentasPage from './pages/VentasPage'
import './styles/App.css'

function AppShell() {
  const { usuario, cargando } = useAuth()

  if (cargando) {
    return <div className="app-loading">Verificando sesión...</div>
  }

  return (
    <>
      {usuario && <Navbar />}
      <main className="app-main">
        <Routes>
          <Route path="/login" element={<LoginPage />} />
          <Route element={<RutaProtegida />}>
            <Route path="/" element={<Navigate to="/insumos" replace />} />
            <Route path="/insumos" element={<InsumosPage />} />
            <Route path="/productos" element={<ProductosPage />} />
            <Route path="/stock/insumos" element={<StockInsumosPage />} />
            <Route path="/stock/productos" element={<StockProductosPage />} />
            <Route path="/incidencias" element={<IncidenciasPage />} />
            <Route path="/proveedores" element={<ProveedoresPage />} />
            <Route path="/clientes" element={<ClientesPage />} />
            <Route path="/ventas" element={<VentasPage />} />
            <Route path="/ventas/precios" element={<PreciosTipoClientePage />} />
            <Route path="/caja" element={<CajaPage />} />
            <Route path="/caja/historial" element={<CajaHistorialPage />} />
            <Route element={<RutaProtegida soloAdmin />}>
              <Route path="/stock/ingresos" element={<IngresosMercaderiaPage />} />
              <Route path="/caja/revision" element={<CajaRevisionPage />} />
              <Route path="/costos" element={<CostosPage />} />
              <Route path="/usuarios" element={<UsuariosPage />} />
              <Route path="/auditoria" element={<AuditoriaPage />} />
              <Route
                path="/reportes/ventas-por-periodo"
                element={<ReporteVentasPorPeriodoPage />}
              />
              <Route
                path="/reportes/ventas-por-producto"
                element={<ReporteVentasPorProductoPage />}
              />
              <Route
                path="/reportes/ventas-por-cliente"
                element={<ReporteVentasPorClientePage />}
              />
              <Route
                path="/reportes/ventas-por-vendedor"
                element={<ReporteVentasPorVendedorPage />}
              />
              <Route
                path="/reportes/evolucion-ventas"
                element={<ReporteComparacionEstacionalPage />}
              />
              <Route
                path="/reportes/cierres-caja"
                element={<ReporteCierresCajaPage />}
              />
              <Route
                path="/reportes/stock-actual"
                element={<ReporteStockActualPage />}
              />
              <Route
                path="/reportes/movimientos-stock"
                element={<ReporteMovimientosStockPage />}
              />
              <Route
                path="/reportes/incidencias-descartes"
                element={<ReporteIncidenciasDescartesPage />}
              />
              <Route
                path="/reportes/costos-por-tipo"
                element={<ReporteCostosPorTipoPage />}
              />
              <Route
                path="/reportes/resultado-periodo"
                element={<ReporteResultadoPeriodoPage />}
              />
            </Route>
          </Route>
          <Route path="*" element={<Navigate to="/insumos" replace />} />
        </Routes>
      </main>
    </>
  )
}

function App() {
  return (
    <BrowserRouter>
      <ThemeProvider>
        <AuthProvider>
          <AppShell />
        </AuthProvider>
      </ThemeProvider>
    </BrowserRouter>
  )
}

export default App
