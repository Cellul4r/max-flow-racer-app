import { resolve } from 'node:path'
import { defineConfig } from 'orval'

const outputDirectory = process.env.OPENAPI_OUTPUT_DIR ?? './src/api/generated'

export default defineConfig({
  maxFlowRacer: {
    input: process.env.OPENAPI_INPUT ?? './openapi.json',
    output: {
      target: resolve(outputDirectory, 'api.ts'),
      schemas: { path: resolve(outputDirectory, 'models.ts'), mode: 'single' },
      mode: 'single',
      client: 'react-query',
      httpClient: 'fetch',
      baseUrl: '',
      clean: true,
      override: {
        mutator: { path: resolve('src/api/http.ts'), name: 'apiFetch' },
        fetch: { includeHttpResponseReturnType: false },
      },
    },
  },
})
