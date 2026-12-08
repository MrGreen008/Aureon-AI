import tailwindcss from '@tailwindcss/vite';
import react from '@vitejs/plugin-react';
import { defineConfig } from 'vite';

export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    port: 3000,
    strictPort: true,
    proxy: {
      '/api/v1/health': 'http://127.0.0.1:8080',
      '/api/v1/auth/': 'http://127.0.0.1:8080',
      '/api/v1/document-previews': 'http://127.0.0.1:8080',
      '/api/v1/documents': 'http://127.0.0.1:8080',
      '/api/v1/requests': 'http://127.0.0.1:8080',
      '/api/v1/cases': 'http://127.0.0.1:8080',
    },
  },
});
