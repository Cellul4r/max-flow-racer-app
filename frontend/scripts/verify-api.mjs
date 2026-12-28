import { spawnSync } from 'node:child_process'
import { mkdtemp, writeFile, readFile, readdir, rm } from 'node:fs/promises'
import { dirname, relative, resolve } from 'node:path'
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

/** Every generated file, keyed by its path inside the output folder. */
async function snapshot() {
  const entries = await readdir(output, { recursive: true, withFileTypes: true })
  const files = entries.filter(entry => entry.isFile()).map(entry => resolve(entry.parentPath, entry.name)).sort()
  return new Map(await Promise.all(files.map(async file => [relative(output, file), await readFile(file, 'utf8')])))
}

try {
  const dto = { type: 'object', required: ['id'], properties: { id: { type: 'string' } } }
  const responseOf = name => ({
    description: `${name} DTO`,
    content: { 'application/json': { schema: { $ref: `#/components/schemas/${name}` } } },
  })
  const response = responseOf('Example')
  const input = resolve(temporary, 'openapi.json')
  await writeFile(input, JSON.stringify({
    openapi: '3.0.3', info: { title: 'Generation fixture', version: '1' },
    paths: {
      // Two tags: generation splits operations into one folder per tag (one per backend module).
      '/examples': {
        get: { tags: ['examples'], operationId: 'listExamples', responses: { 200: response, 409: response } },
        post: {
          tags: ['examples'],
          operationId: 'createExample',
          requestBody: { required: true, content: { 'application/json': { schema: dto } } },
          responses: { 201: response, 400: response },
        },
      },
      '/others': {
        // Example is used by both tags, and Other only by this one.
        get: { tags: ['others'], operationId: 'listOthers', responses: { 200: responseOf('Other'), 409: response } },
      },
    },
    components: { schemas: { Example: dto, Other: dto } },
  }))
  const env = { ...process.env, OPENAPI_INPUT: input, OPENAPI_OUTPUT_DIR: output }
  const args = ['--config', 'orval.config.ts']
  run('node_modules/orval/dist/bin/orval.mjs', args, env)
  const before = await snapshot()
  const examples = before.get('examples/examples.ts')
  const others = before.get('others/others.ts')
  if (!examples || !others) {
    throw new Error(`Expected one file per tag, got: ${[...before.keys()].join(', ')}`)
  }
  if (!examples.includes('useListExamples') || !examples.includes('useCreateExample') ||
      !examples.includes('apiFetch')) throw new Error('Query/mutation hooks or HTTP adapter are missing.')
  if (examples.includes('useListOthers') || !others.includes('useListOthers')) {
    throw new Error('Operations are not split by tag.')
  }
  if (!before.has('models/others/other.ts') || !before.has('models/example.ts')) {
    throw new Error('Expected a tag\'s own DTOs in models/<tag>/ and shared ones in models/, got: ' +
      [...before.keys()].filter(file => file.startsWith('models/')).join(', '))
  }
  run('node_modules/typescript/bin/tsc', [
    '--ignoreConfig', '--noEmit', '--skipLibCheck', '--target', 'ES2023', '--module', 'ESNext',
    '--moduleResolution', 'bundler', '--lib', 'ES2023,DOM', '--types', 'vite/client',
    ...[...before.keys()].filter(file => file.endsWith('.ts')).map(file => resolve(output, file)),
    'src/vite-env.d.ts',
  ])
  run('node_modules/orval/dist/bin/orval.mjs', args, env)
  const again = await snapshot()
  if (again.size !== before.size || [...before].some(([file, text]) => again.get(file) !== text)) {
    throw new Error('Generation is not deterministic.')
  }
  run('node_modules/orval/dist/bin/orval.mjs', [...args, '--outdated'], env)
  await writeFile(resolve(output, 'examples/examples.ts'), `${examples}\n// Stale output\n`)
  const stale = spawnSync(process.execPath, [resolve(frontend, 'node_modules/orval/dist/bin/orval.mjs'),
    ...args, '--outdated'], { cwd: frontend, env, stdio: 'pipe' })
  if (stale.error) throw stale.error
  if (stale.status !== 1) throw new Error('Outdated-output detection did not reject a changed generated file.')
  console.log('Verified the per-tag split of hooks and DTOs, typed query/mutation hooks, compilation, deterministic output, and stale-file detection.')
} finally {
  await rm(temporary, { recursive: true, force: true })
}
