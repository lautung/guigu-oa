import { execFileSync } from 'node:child_process'
import { readFileSync } from 'node:fs'
import { basename, dirname, extname, relative, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..')

// 零容忍：全仓受控文本文件都过这道门，没有历史文档白名单，也没有 @author 行豁免。
// 旧品牌、课程、面试作品与二开改造词汇一律不得回流。

// #318 重命名仓库之前，README 徽章与文档里指向 Issues/Advisories 的外链必须可点，
// 而当时的仓库地址就是 github.com/lautung/guigu-oa。这里只放行「紧跟 github.com/lautung/」
// 的完整仓库 URL 前缀，不放行裸词，也不放行 guigu-oa-* 之类的派生命名。
// TODO(#318)：仓库重命名为 lautung/lingshu-oa 后删除此白名单。
const REPO_URL_PREFIX = /(?:https?:\/\/)?(?:www\.)?github\.com\/lautung\/guigu-oa(?![A-Za-z0-9_-])/g
const REPO_URL_PLACEHOLDER = '<legacy-repo-url>'

const TEXT_EXTENSIONS = new Set([
  '.java',
  '.xml',
  '.yml',
  '.yaml',
  '.md',
  '.sh',
  '.mjs',
  '.js',
  '.ts',
  '.vue',
  '.json',
  '.sql',
  '.properties',
  '.html',
  '.conf',
  '.template',
  '.toml',
  '.txt',
])
const TEXT_FILENAMES = new Set(['Dockerfile', 'compose.yaml', 'AGENTS.md', 'README.md'])

const LEGACY_TERMS = [
  { label: 'com.atguigu 包名', pattern: /com\.atguigu|com\/atguigu/ },
  { label: 'GuiguException', pattern: /GuiguException/ },
  { label: 'ServiceAuthApplication', pattern: /ServiceAuthApplication/ },
  { label: 'guigu.oa. 配置前缀', pattern: /guigu\.oa\./ },
  { label: 'GUIGU_OA_ 环境变量前缀', pattern: /GUIGU_OA_/ },
  { label: 'guigu.jwt. 配置前缀', pattern: /guigu\.jwt\./ },
  { label: 'guigu-oa-parent 坐标', pattern: /guigu-oa-parent/ },
  { label: 'service-oa 服务名', pattern: /(?<![A-Za-z0-9_-])service-oa(?![A-Za-z0-9_-])/ },
  { label: 'guigu-oa / guigu_oa 旧仓库名', pattern: /guigu[-_]oa/ },
  { label: '尚硅谷', pattern: /尚硅谷/ },
  { label: '谷粒', pattern: /谷粒/ },
  { label: '云尚', pattern: /云尚/ },
  { label: '面试作品', pattern: /面试作品/ },
  { label: '二开', pattern: /二开/ },
]

const files = execFileSync('git', ['ls-files', '--full-name', '-z'], { cwd: root, encoding: 'utf8' })
  .split('\0')
  .filter(Boolean)

const errors = []
let scannedFiles = 0

for (const file of files) {
  // 检查器自身含旧词模式字面量，不参与扫描。
  if (file.endsWith('check-legacy-terms.mjs')) continue
  const extension = extname(file)
  if (!TEXT_EXTENSIONS.has(extension) && !TEXT_FILENAMES.has(basename(file))) continue

  scannedFiles += 1
  const text = readFileSync(resolve(root, file), 'utf8')
  text.split('\n').forEach((line, index) => {
    const scannable = line.replace(REPO_URL_PREFIX, REPO_URL_PLACEHOLDER)
    for (const term of LEGACY_TERMS) {
      if (!term.pattern.test(scannable)) continue
      errors.push(`${relative(root, file)}:${index + 1} 旧品牌词 ${term.label}：${line.trim().slice(0, 120)}`)
    }
  })
}

if (errors.length) {
  console.error(`旧品牌词检查失败（零容忍，已扫 ${scannedFiles} 个文本文件）：`)
  for (const error of errors) console.error(`  - ${error}`)
  process.exit(1)
}

console.log(`legacy terms ok (${scannedFiles} text files scanned, 0 allowed prefixes)`)
