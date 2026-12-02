#!/usr/bin/env node
// 门禁自测：证明每个 check 脚本在违规出现时真的会红，而不是恒绿。
//
// 为什么需要：`check-*.mjs` 的「能变红」一直靠人肉临时验证，而人肉样本天然偏向
// 主流文件类型。#314 的零容忍门禁就是这样漏掉 Makefile/.env.example 的——
// 验证时用了 .md，恰好绕过盲区，门禁绿了但漏检真实存在。
//
// 做法：对每个 check 注入一处已知违规 → 断言退出码非零 → finally 还原。
// 注入点在真实仓库上，因为所有 check 的 root 都是相对自身文件解析的，
// 复制到临时目录会连同被测数据一起复制，测不出真实布局的问题。
import { execFileSync, spawnSync } from 'node:child_process'
import { symlinkSync, unlinkSync, readFileSync, writeFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..')

function run(script) {
  const result = spawnSync('node', [script], { cwd: root, encoding: 'utf8' })
  return { code: result.status, stdout: result.stdout + result.stderr }
}

// 在 file 上追加 text，跑 script 断言红，最后无论成败都还原。
function expectRed({ name, script, file, append, expectPattern }) {
  const path = resolve(root, file)
  const original = readFileSync(path)
  try {
    writeFileSync(path, original.toString('utf8') + append)
    const { code, stdout } = run(script)
    if (code === 0) {
      return `✗ ${name}：注入违规后 ${script} 仍然通过（门禁形同虚设）`
    }
    if (expectPattern && !expectPattern.test(stdout)) {
      return `✗ ${name}：${script} 变红但未指名注入点（期望匹配 ${expectPattern}）\n${stdout.slice(0, 400)}`
    }
    return null
  } finally {
    writeFileSync(path, original)
  }
}

// 先确认基线是绿的：红基线下「注入后还是红」证明不了任何事。
function expectGreen({ name, script }) {
  const { code, stdout } = run(script)
  if (code !== 0) {
    return `✗ ${name}：基线不是绿的，自测前提不成立\n${stdout.slice(0, 400)}`
  }
  return null
}

const cases = [
  {
    // #314 的实测盲区：无扩展名与点开头的文件都不在旧白名单里。
    // 这两个样本必须留在用例中，否则同一类回归会静默复发。
    //
    // 旧词用拼接构造而不是字面量：本文件本身也受零容忍门禁扫描，
    // 写字面量会让门禁正确地拦下自测脚本自己。
    name: '零容忍门禁 · Makefile（无扩展名）',
    script: 'scripts/check-legacy-terms.mjs',
    file: 'Makefile',
    append: `\n# ${['gui', 'gu-oa'].join('')}\n`,
    expectPattern: /Makefile:\d+/,
  },
  {
    name: '零容忍门禁 · .env.example（点开头）',
    script: 'scripts/check-legacy-terms.mjs',
    file: '.env.example',
    append: `\nSELF_TEST_LEGACY=${['gui', 'gu_oa'].join('')}_probe\n`,
    expectPattern: /\.env\.example:\d+/,
  },
  {
    // #319 实际事故：web/node_modules 被提交成指向本机路径的符号链接，
    // 而 `statSync().isFile()` 对目录链接返回 false，门禁整条链接都没看。
    name: '零容忍门禁 · 符号链接目标（node_modules 事故）',
    script: 'scripts/check-legacy-terms.mjs',
    file: 'Makefile',
    special: 'legacy-symlink',
  },
  {
    name: 'Playwright 版本一致性',
    script: 'web/scripts/check-test-tooling.mjs',
    file: 'web/package.json',
    append: '',
    // package.json 是 JSON，追加会破坏语法；改用就地替换（见下方 special case）。
    special: 'playwright-range',
  },
]

const failures = []

const greenTargets = new Set(cases.map((item) => item.script))
for (const script of greenTargets) {
  const failure = expectGreen({ name: script, script })
  if (failure) failures.push(failure)
}

for (const item of cases) {
  if (item.special === 'playwright-range') {
    const path = resolve(root, item.file)
    const original = readFileSync(path)
    try {
      const text = original.toString('utf8')
      const mutated = text.replace(/("@playwright\/test":\s*")[^"]+(")/, '$1^1.64.0$2')
      if (mutated === text) {
        failures.push(`✗ ${item.name}：fixture 未命中 @playwright/test 字段，用例已失效`)
        continue
      }
      writeFileSync(path, mutated)
      const { code, stdout } = run(item.script)
      if (code === 0) {
        failures.push(`✗ ${item.name}：版本改为范围区间后仍通过`)
      } else if (!/精确版本/.test(stdout)) {
        failures.push(`✗ ${item.name}：变红但未指名原因\n${stdout.slice(0, 400)}`)
      }
    } finally {
      writeFileSync(path, original)
    }
    continue
  }
  if (item.special === 'legacy-symlink') {
    // 造一条指向旧仓库路径的符号链接并 `git add`（门禁按 git ls-files 取文件），
    // 断言门禁报出链接目标、且不因悬空/目录目标崩溃。
    const linkRel = '.self-test-legacy-link'
    const linkPath = resolve(root, linkRel)
    try {
      symlinkSync(`/Users/nobody/${['gui', 'gu-oa'].join('')}/web/node_modules`, linkPath)
      execFileSync('git', ['add', '-f', linkRel], { cwd: root })
      const { code, stdout } = run(item.script)
      if (code === 0) {
        failures.push(`✗ ${item.name}：指向旧仓库路径的符号链接未被拦下`)
      } else if (!/符号链接目标含旧品牌词/.test(stdout)) {
        failures.push(`✗ ${item.name}：变红但未指名符号链接目标\n${stdout.slice(0, 400)}`)
      }
    } catch (error) {
      failures.push(`✗ ${item.name}：用例自身失败 —— ${error.message}`)
    } finally {
      try {
        execFileSync('git', ['rm', '--cached', '-q', linkRel], { cwd: root })
      } catch {
        // 未成功 add 时忽略。
      }
      try {
        unlinkSync(linkPath)
      } catch {
        // 未成功创建时忽略。
      }
    }
    continue
  }
  const failure = expectRed(item)
  if (failure) failures.push(failure)
}

if (failures.length) {
  console.error('门禁自测失败：')
  for (const failure of failures) console.error(`  - ${failure}`)
  process.exit(1)
}

console.log(`check self-test ok (${cases.length} injection cases, ${greenTargets.size} baselines green)`)
