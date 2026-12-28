import { resolve } from 'node:path'
import { defineConfig } from 'orval'

const outputDirectory = process.env.OPENAPI_OUTPUT_DIR ?? './src/api/generated'

export default defineConfig({
  maxFlowRacer: {
    input: process.env.OPENAPI_INPUT ?? './openapi.json',
    output: {
      // One folder per OpenAPI tag, which the backend sets to its module (@Tag on each controller):
      // <tag>/<tag>.ts holds that module's hooks, and models/<tag>/ its types, one file each.
      // Types that several modules use are in models/ itself. Import all of them from '@/api/generated/models'.
      target: resolve(outputDirectory, 'api.ts'),
      schemas: { path: resolve(outputDirectory, 'models'), splitByTags: true },
      mode: 'tags-split',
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
