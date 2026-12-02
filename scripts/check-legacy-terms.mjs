import { execFileSync } from 'node:child_process'
import { readFileSync, statSync } from 'node:fs'
import { dirname, relative, resolve } from 'node:path'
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

// 不再按扩展名/文件名白名单收集：零容忍门禁必须覆盖所有受控文件，否则
// Makefile、.env.example 这类无扩展名或无白名单名的文件会漏扫。
// 二进制探测：前 8000 字节内出现 NUL 字节即视为二进制并跳过。
const BINARY_PROBE_BYTES = 8000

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
let skippedBinary = 0

for (const file of files) {
  // 检查器自身含旧词模式字面量，不参与扫描。
  if (file.endsWith('check-legacy-terms.mjs')) continue
  const absPath = resolve(root, file)
  // 仓库里有指向目录的受控符号链接（.claude/skills/*），跳过非普通文件。
  if (!statSync(absPath).isFile()) continue
  const buf = readFileSync(absPath)
  if (buf.subarray(0, BINARY_PROBE_BYTES).includes(0)) {
    skippedBinary += 1
    continue
  }

  scannedFiles += 1
  const text = buf.toString('utf8')
  text.split('\n').forEach((line, index) => {
    const scannable = line.replace(REPO_URL_PREFIX, REPO_URL_PLACEHOLDER)
    for (const term of LEGACY_TERMS) {
      if (!term.pattern.test(scannable)) continue
      errors.push(`${relative(root, file)}:${index + 1} 旧品牌词 ${term.label}：${line.trim().slice(0, 120)}`)
    }
  })
}

if (errors.length) {
  console.error(`旧品牌词检查失败（零容忍，已扫 ${scannedFiles} 个受控文件，跳过 ${skippedBinary} 个二进制文件）：`)
  for (const error of errors) console.error(`  - ${error}`)
  process.exit(1)
}

console.log(
  `legacy terms ok (${scannedFiles} tracked files scanned, ${skippedBinary} binary skipped, 0 allowed prefixes)`,
)
