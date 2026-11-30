import '@fontsource/encode-sans-expanded/400.css'
import '@fontsource/encode-sans-expanded/500.css'
import '@fontsource/encode-sans-expanded/600.css'
import '@fontsource/encode-sans-expanded/700.css'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { Provider } from 'react-redux'
import App from './App'
import { AppThemeProvider } from './components/ThemeMode'
import { ToastProvider } from './components/Toast'
import './index.css'
import { store } from './store/store'

const queryClient = new QueryClient({
  defaultOptions: { queries: { retry: false, refetchOnWindowFocus: false, staleTime: 15_000 } },
})

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <Provider store={store}>
      <QueryClientProvider client={queryClient}>
        <AppThemeProvider>
          <ToastProvider>
            <App />
          </ToastProvider>
        </AppThemeProvider>
      </QueryClientProvider>
    </Provider>
  </StrictMode>,
)
