import { readFileSync } from 'node:fs'
import { env } from 'node:process'
import react from '@vitejs/plugin-react'
import { defineConfig } from 'vite'

const httpsKey = env.DEV_HTTPS_KEY
const httpsCert = env.DEV_HTTPS_CERT

if (Boolean(httpsKey) !== Boolean(httpsCert)) {
  throw new Error("Set both DEV_HTTPS_KEY and DEV_HTTPS_CERT to enable local HTTPS.")
}

const https = httpsKey && httpsCert
  ? { key: readFileSync(httpsKey), cert: readFileSync(httpsCert) }
  : undefined

// https://vite.dev/config/
export default defineConfig({
  plugins: [react()],
  server: {
    host: "0.0.0.0",
    https,
    proxy: {
      "/api": {
        target: "http://localhost:8080",
        changeOrigin: true,
        configure(proxy) {
          proxy.on("proxyReq", (proxyReq) => {
            proxyReq.setHeader("Origin", "http://localhost:5173");
          });
        },
      },
    },
  },
})
