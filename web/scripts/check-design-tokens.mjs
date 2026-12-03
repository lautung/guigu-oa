import { readFileSync, readdirSync } from 'node:fs'
import { dirname, join, relative, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

/**
 * 守卫 ADR 0078 设计令牌边界：
 * 全站 `web/src/` 内引用的 `var(--ls-*)` 必须全部在 `src/styles/tokens.css` 中有定义，
 * 避免模板重写时出现拼写偏差或孤立变量静默回退。
 */

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..')
const srcRoot = join(root, 'src')
const tokensPath = join(srcRoot, 'styles/tokens.css')
const TOKEN_DEF = /(--ls-[a-z0-9-]+)\s*:/gi
const TOKEN_REF = /var\(\s*(--ls-[a-z0-9-]+)/gi
const SCAN_EXTS = new Set(['.vue', '.css', '.scss', '.ts'])

function walkSourceFiles(directory) {
  return readdirSync(directory, { withFileTypes: true }).flatMap((entry) => {
    const path = join(directory, entry.name)
    if (entry.isDirectory()) return walkSourceFiles(path)
    if (!entry.isFile()) return []
    const dot = entry.name.lastIndexOf('.')
    return dot !== -1 && SCAN_EXTS.has(entry.name.slice(dot)) ? [path] : []
  })
}

function lineOf(text, index) {
  return text.slice(0, index).split('\n').length
}

const tokensText = readFileSync(tokensPath, 'utf8')
const definedTokens = new Set([...tokensText.matchAll(TOKEN_DEF)].map((m) => m[1]))

if (definedTokens.size === 0) {
  console.error('设计令牌检查失败：未从 src/styles/tokens.css 提取到任何 --ls-* 定义。')
  process.exit(1)
}

const offenders = []
const files = walkSourceFiles(srcRoot)

for (const file of files) {
  const text = readFileSync(file, 'utf8')
  const rel = relative(root, file)
  for (const match of text.matchAll(TOKEN_REF)) {
    const tokenName = match[1]
    if (!definedTokens.has(tokenName)) {
      offenders.push(`${rel}:${lineOf(text, match.index)} 引用了未定义的令牌 ${tokenName}`)
    }
  }
}

if (offenders.length) {
  console.error('设计令牌检查失败：发现未在 src/styles/tokens.css 中定义的 --ls-* 变量引用：')
  for (const line of offenders) console.error(`  - ${line}`)
  process.exit(1)
}

console.log(
  `design tokens ok (${definedTokens.size} defined tokens, ${files.length} files scanned)`,
)
