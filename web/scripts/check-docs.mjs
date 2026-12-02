import { existsSync, readFileSync, readdirSync, statSync } from 'node:fs'
import { dirname, join, relative, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const root = resolve(dirname(fileURLToPath(import.meta.url)), '../..')
const evidenceRoot = join(root, 'docs/testing/evidence')

// #314：历史证据快照已不再入仓，原始证据只留 CI artifact 与本机目录。
// 体积上限规则保留作防回流：目录不存在时跳过，一旦有人把证据重新提交进来仍会被拦。
const EVIDENCE_FILE_LIMIT = 100 * 1024
const EVIDENCE_DIR_LIMIT = 5 * 1024 * 1024
const SKIP_DIRS = new Set([
  '.git',
  '.zcode',
  '.agents',
  'node_modules',
  'target',
  'dist',
  'coverage',
  'coverage-report',
  'test-results',
])
const SKIP_PATHS = new Set(['perf/results', 'perf/snapshot'])

const errors = []

function walk(dir, onFile) {
  for (const entry of readdirSync(dir, { withFileTypes: true })) {
    const path = join(dir, entry.name)
    const rel = relative(root, path).split('\\').join('/')
    if (entry.isDirectory()) {
      if (SKIP_DIRS.has(entry.name) || SKIP_PATHS.has(rel)) continue
      walk(path, onFile)
      continue
    }
    if (entry.isFile()) onFile(path)
  }
}

function mask(segment) {
  return segment.replace(/[^\n]/g, ' ')
}

function maskCode(text) {
  return text
    .replace(/^```[^\n]*\n[\s\S]*?^```[^\n]*$/gm, mask)
    .replace(/^~~~[^\n]*\n[\s\S]*?^~~~[^\n]*$/gm, mask)
    .replace(/`[^`\n]*`/g, mask)
}

function isExternal(target) {
  return (
    target === '' ||
    target.startsWith('#') ||
    target.startsWith('//') ||
    target.includes('://') ||
    target.startsWith('mailto:')
  )
}

function lineOf(text, index) {
  return text.slice(0, index).split('\n').length
}

function checkTarget(markdownPath, rawTarget, line) {
  let target = rawTarget.trim()
  if (target.startsWith('<')) {
    const end = target.indexOf('>')
    target = end === -1 ? target.slice(1) : target.slice(1, end)
  } else {
    target = target.split(/\s+/)[0]
  }
  if (isExternal(target)) return false

  target = target.split('#')[0].split('?')[0]
  if (!target) return false
  try {
    target = decodeURIComponent(target)
  } catch {
    // 保留原样，交给 existsSync 判定
  }

  const base = target.startsWith('/') ? root : dirname(markdownPath)
  const resolved = resolve(base, target.replace(/^\//, ''))
  if (!existsSync(resolved)) {
    errors.push(`${relative(root, markdownPath)}:${line} 链接目标不存在：${rawTarget}`)
  }
  return true
}

function checkMarkdownLinks(markdownPath) {
  const text = readFileSync(markdownPath, 'utf8')
  const masked = maskCode(text)
  let checked = 0

  for (const match of masked.matchAll(/\[[^\]]*\]\(([^)\n]+)\)/g)) {
    if (checkTarget(markdownPath, match[1], lineOf(masked, match.index))) checked += 1
  }
  for (const match of masked.matchAll(/^[ \t]{0,3}\[[^\]]+\]:[ \t]*(?:<([^>\n]+)>|(\S+))/gm)) {
    if (checkTarget(markdownPath, match[1] ?? match[2], lineOf(masked, match.index))) {
      checked += 1
    }
  }
  return checked
}

function formatSize(bytes) {
  if (bytes >= 1024 * 1024) return `${(bytes / 1024 / 1024).toFixed(1)}MB`
  return `${Math.round(bytes / 1024)}KB`
}

function checkEvidenceSize() {
  if (!existsSync(evidenceRoot)) return 0
  let total = 0
  walk(evidenceRoot, (path) => {
    const size = statSync(path).size
    total += size
    if (size > EVIDENCE_FILE_LIMIT) {
      errors.push(
        `${relative(root, path)} 超过单文件上限：${formatSize(size)} > ${formatSize(EVIDENCE_FILE_LIMIT)}`,
      )
    }
  })
  if (total > EVIDENCE_DIR_LIMIT) {
    errors.push(
      `docs/testing/evidence 超过目录上限：${formatSize(total)} > ${formatSize(EVIDENCE_DIR_LIMIT)}`,
    )
  }
  return total
}

// #314：历史证据快照不再入仓，逐轮证据只留 CI artifact 与本机目录。原先「行内代码里的
// evidence 路径必须存在」的检查随之失去对象（没有任何入仓.md再指向已删目录），故删除；
// 体积上限保留作防回流，见 checkEvidenceSize。

// ADR 编号是跨文件的引用键（代码注释、记忆、别的 ADR 都写 `ADR 0050`），撞号会静默变歧义。
// 只查命名形状与编号唯一性：空洞可能是有意退役，不查连续性。
function checkAdrNames() {
  const adrRoot = join(root, 'docs/adr')
  if (!existsSync(adrRoot)) return 0
  const seen = new Map()
  let count = 0

  for (const name of readdirSync(adrRoot).filter((entry) => entry.endsWith('.md'))) {
    const match = /^(\d{4})-\S.*\.md$/.exec(name)
    if (!match) {
      errors.push(`docs/adr/${name} 不符合 0001-slug.md 命名`)
      continue
    }
    count += 1
    if (seen.has(match[1])) {
      errors.push(`docs/adr/${name} 与 ${seen.get(match[1])} 编号重复（${match[1]}）`)
      continue
    }
    seen.set(match[1], name)
  }
  return count
}

let markdownFiles = 0
let linkCount = 0

walk(root, (path) => {
  if (!path.endsWith('.md')) return
  markdownFiles += 1
  linkCount += checkMarkdownLinks(path)
})

const evidenceSize = checkEvidenceSize()
const adrCount = checkAdrNames()

if (errors.length) {
  console.error('文档检查失败：')
  for (const error of errors) console.error(`  - ${error}`)
  process.exit(1)
}

console.log(
  `docs ok (${markdownFiles} markdown files, ${linkCount} relative links, ${adrCount} ADRs, evidence ${formatSize(
    evidenceSize,
  )})`,
)
