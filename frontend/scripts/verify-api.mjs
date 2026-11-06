import { spawnSync } from 'node:child_process'
import { mkdtemp, writeFile, readFile, rm } from 'node:fs/promises'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const frontend = resolve(dirname(fileURLToPath(import.meta.url)), '..')
const temporary = await mkdtemp(resolve(frontend, '.api-fixture-'))
const output = resolve(temporary, 'generated')

function run(script, args = [], env = process.env) {
  const result = spawnSync(process.execPath, [resolve(frontend, script), ...args], {
    cwd: frontend, env, stdio: 'inherit',
  })
  if (result.error) throw result.error
  if (result.status !== 0) throw new Error(`Verification failed: ${script}`)
}

try {
  const dto = { type: 'object', required: ['id'], properties: { id: { type: 'string' } } }
  const response = {
    description: 'Example DTO',
    content: { 'application/json': { schema: { $ref: '#/components/schemas/Example' } } },
  }
  const input = resolve(temporary, 'openapi.json')
  await writeFile(input, JSON.stringify({
    openapi: '3.0.3', info: { title: 'Generation fixture', version: '1' },
    paths: {
      '/examples': {
        get: { operationId: 'listExamples', responses: { 200: response, 409: response } },
        post: {
          operationId: 'createExample',
          requestBody: { required: true, content: { 'application/json': { schema: dto } } },
          responses: { 201: response, 400: response },
        },
      },
    },
    components: { schemas: { Example: dto } },
  }))
  const env = { ...process.env, OPENAPI_INPUT: input, OPENAPI_OUTPUT_DIR: output }
  const args = ['--config', 'orval.config.ts']
  run('node_modules/orval/dist/bin/orval.mjs', args, env)
  const before = await readFile(resolve(output, 'api.ts'), 'utf8')
  if (!before.includes('useListExamples') || !before.includes('useCreateExample') ||
      !before.includes('apiFetch')) throw new Error('Query/mutation hooks or HTTP adapter are missing.')
  run('node_modules/typescript/bin/tsc', [
    '--ignoreConfig', '--noEmit', '--skipLibCheck', '--target', 'ES2023', '--module', 'ESNext',
    '--moduleResolution', 'bundler', '--lib', 'ES2023,DOM', '--types', 'vite/client',
    resolve(output, 'api.ts'), 'src/vite-env.d.ts',
  ])
  run('node_modules/orval/dist/bin/orval.mjs', args, env)
  if (await readFile(resolve(output, 'api.ts'), 'utf8') !== before) {
    throw new Error('Generation is not deterministic.')
  }
  run('node_modules/orval/dist/bin/orval.mjs', [...args, '--outdated'], env)
  await writeFile(resolve(output, 'api.ts'), `${before}\n// Stale output\n`)
  const stale = spawnSync(process.execPath, [resolve(frontend, 'node_modules/orval/dist/bin/orval.mjs'),
    ...args, '--outdated'], { cwd: frontend, env, stdio: 'pipe' })
  if (stale.error) throw stale.error
  if (stale.status !== 1) throw new Error('Outdated-output detection did not reject a changed generated file.')
  console.log('Verified DTOs, typed query/mutation hooks, compilation, deterministic output, and stale-file detection.')
} finally {
  await rm(temporary, { recursive: true, force: true })
}
