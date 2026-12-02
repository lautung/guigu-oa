import { readdirSync, readFileSync } from 'node:fs'
import { dirname, extname, join, relative, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..')
const pkg = JSON.parse(readFileSync(join(root, 'package.json'), 'utf8'))
const vitest = pkg.devDependencies?.vitest
const coverage = pkg.devDependencies?.['@vitest/coverage-v8']

if (!vitest || !coverage) {
  console.error('vitest 与 @vitest/coverage-v8 必须同时存在于 devDependencies')
  process.exit(1)
}

if (vitest !== coverage) {
  console.error(`@vitest/coverage-v8 (${coverage}) 必须与 vitest (${vitest}) 同版本`)
  process.exit(1)
}

// #315：CI 跑在官方 Playwright 镜像里，镜像 tag 的版本必须与本地依赖精确一致，
// 否则浏览器二进制与测试框架错配，症状是跑到一半才炸（或是更难查的 selector 差异）。
// 依赖侧必须是精确版本：`^1.64.0` 允许装到 1.65，镜像却还是 1.64。
const playwrightPkg = pkg.devDependencies?.['@playwright/test']
const playwrightExact = /^\d+\.\d+\.\d+$/

if (!playwrightPkg) {
  console.error('devDependencies 缺少 @playwright/test')
  process.exit(1)
}

if (!playwrightExact.test(playwrightPkg)) {
  console.error(
    `@playwright/test 必须是精确版本（如 1.64.0），实际为 ${playwrightPkg}：` +
      'CI 的 Playwright 容器 tag 无法跟随范围版本（#315）',
  )
  process.exit(1)
}

// 扫全部 workflow，而不是硬编码文件名清单：新增 workflow 引用容器时同样要校验，
// 硬编码清单会让新文件天然绕过门禁。release.yml 之类不引用容器的文件扫到 0 个引用不影响。
const workflowsDir = resolve(root, '..', '.github', 'workflows')
const workflowFiles = readdirSync(workflowsDir)
  .filter((name) => name.endsWith('.yml') || name.endsWith('.yaml'))
  .sort()

if (workflowFiles.length === 0) {
  console.error(`没有在 ${workflowsDir} 找到任何 workflow`)
  process.exit(1)
}

const CONTAINER_IMAGE = /mcr\.microsoft\.com\/playwright:v(\d+\.\d+\.\d+)-/g
const containerReferences = []

for (const name of workflowFiles) {
  const text = readFileSync(join(workflowsDir, name), 'utf8')
  for (const match of text.matchAll(CONTAINER_IMAGE)) {
    containerReferences.push({ file: name, version: match[1] })
  }
}

// 找不到任何容器引用说明流水线漂了：Playwright 容器应当至少在一个 workflow 里出现。
if (containerReferences.length === 0) {
  console.error(
    `没有任何 workflow 引用 mcr.microsoft.com/playwright:v<version>- 容器：` +
      `流水线已不再用官方镜像，请同步更新本检查（#315）`,
  )
  process.exit(1)
}

const mismatched = containerReferences.filter((ref) => ref.version !== playwrightPkg)

if (mismatched.length > 0) {
  const detail = mismatched
    .map((ref) => `.github/workflows/${ref.file} → v${ref.version}`)
    .join('\n')
  console.error(
    `@playwright/test (${playwrightPkg}) 与 Playwright 容器 tag 不一致（#315）：\n${detail}`,
  )
  process.exit(1)
}

// ADR 0070：verify 与 verify:ci 只允许末位单测不同（本地不带覆盖率，CI 带），
// 前置步骤必须逐字相同；否则以后只往一条链加检查，CI 与提交前门禁就会漂移。
const verifyStatic = pkg.scripts?.['verify:static']
const verifySteps = (pkg.scripts?.verify ?? '').split('&&').map((step) => step.trim())
const verifyCiSteps = (pkg.scripts?.['verify:ci'] ?? '').split('&&').map((step) => step.trim())
const staticSteps = verifySteps.slice(0, -1)
const staticCiSteps = verifyCiSteps.slice(0, -1)

if (
  !verifyStatic ||
  staticSteps.length === 0 ||
  staticSteps.join('&&') !== staticCiSteps.join('&&') ||
  verifySteps.at(-1) !== 'npm run test:unit' ||
  verifyCiSteps.at(-1) !== 'npm run test:unit:coverage'
) {
  console.error(
    'verify 与 verify:ci 必须共享同一段 verify:static 前置步骤，末位分别为 test:unit / test:unit:coverage（ADR 0070）',
  )
  process.exit(1)
}

// #226：办事列表行选择器只允许出现在共享 helper 里。security-xss 曾复制一份没有
// #169 首轮正信号的裸扫，在慢 runner 上间歇红；禁止第三次复制。
const WORK_LIST_SELECTOR = '.work-list-item'
const WORK_LIST_HELPER = 'tests/helpers/work-list.ts'
const TEST_EXTENSIONS = new Set(['.ts', '.js', '.vue'])
const SKIP_DIRS = new Set(['node_modules', 'test-results', 'playwright-report'])

const violations = []

function scan(dir) {
  for (const entry of readdirSync(dir, { withFileTypes: true })) {
    const path = join(dir, entry.name)
    if (entry.isDirectory()) {
      if (!SKIP_DIRS.has(entry.name)) scan(path)
      continue
    }
    if (!TEST_EXTENSIONS.has(extname(entry.name))) continue
    const relPath = relative(root, path).split('\\').join('/')
    if (relPath === WORK_LIST_HELPER) continue
    readFileSync(path, 'utf8')
      .split('\n')
      .forEach((line, index) => {
        if (line.includes(WORK_LIST_SELECTOR)) {
          violations.push(`${relPath}:${index + 1}: ${line.trim()}`)
        }
      })
  }
}

scan(join(root, 'tests'))

if (violations.length > 0) {
  console.error(
    `办事列表行选择器 ${WORK_LIST_SELECTOR} 只能出现在 ${WORK_LIST_HELPER}（#226），以下位置请改用共享 helper：\n${violations.join('\n')}`,
  )
  process.exit(1)
}

console.log(
  `test tooling ok (vitest ${vitest}, @playwright/test ${playwrightPkg}, ` +
    `playwright 容器 ${containerReferences.length} 处引用一致)`,
)
