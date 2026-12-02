#!/usr/bin/env node
// 门禁自测：证明每个 check 脚本在违规出现时真的会红，而不是恒绿。
//
// 为什么需要：`check-*.mjs` 的「能变红」一直靠人肉临时验证，而人肉样本天然偏向
// 主流文件类型。#314 的零容忍门禁就是这样漏掉 Makefile/.env.example 的——
// 验证时用了 .md，恰好绕过盲区，门禁绿了但漏检真实存在。
//
// 做法：对每个 check 注入一处已知违规 → 断言退出码非零 → finally 还原。
// 文本类注入点在真实仓库上（check 的 root 相对自身文件解析，复制会连被测数据一起复制）；
// 需要 git 暂存区的用例（符号链接）在临时仓库里自建，避免弄脏真实 index。
import { execFileSync, spawnSync } from 'node:child_process'
import {
  copyFileSync,
  mkdirSync,
  mkdtempSync,
  readFileSync,
  rmSync,
  symlinkSync,
  writeFileSync,
} from 'node:fs'
import { tmpdir } from 'node:os'
import { dirname, join, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..')

function run(script) {
  const result = spawnSync('node', [script], { cwd: root, encoding: 'utf8' })
  return { code: result.status, stdout: result.stdout + result.stderr }
}

// 把 file 的内容换成 mutate(原文)，跑 script 断言红，最后无论成败都还原。
// 所有「就地改写一个文件」的用例都走这一条骨架：追加只是 mutate 的一个特例。
function expectRed({ name, script, file, mutate, expectPattern, redMessage }) {
  const path = resolve(root, file)
  const original = readFileSync(path)
  try {
    const next = mutate(original.toString('utf8'))
    if (next == null) return `✗ ${name}：fixture 未命中目标内容，用例已失效`
    writeFileSync(path, next)
    const { code, stdout } = run(script)
    if (code === 0) {
      return `✗ ${name}：${redMessage ?? `注入违规后 ${script} 仍然通过（门禁形同虚设）`}`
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
    mutate: (text) => `${text}\n# ${['gui', 'gu-oa'].join('')}\n`,
    expectPattern: /Makefile:\d+/,
  },
  {
    name: '零容忍门禁 · .env.example（点开头）',
    script: 'scripts/check-legacy-terms.mjs',
    file: '.env.example',
    mutate: (text) => `${text}\nSELF_TEST_LEGACY=${['gui', 'gu_oa'].join('')}_probe\n`,
    expectPattern: /\.env\.example:\d+/,
  },
  {
    // #319 复审补充：删掉 @author 豁免后，裸课程组织名曾整条绕过门禁。
    // 字面量同样用拼接构造，否则本文件会被自己的门禁拦下。
    name: `零容忍门禁 · 裸 ${['at', 'guigu'].join('')}（@author 形态）`,
    script: 'scripts/check-legacy-terms.mjs',
    file: 'Makefile',
    mutate: (text) => `${text}\n# @author ${['at', 'guigu'].join('')}\n`,
    expectPattern: /课程组织名/,
  },
  {
    // #319 复审补充：旧词曾以全大写形态出现，逐条枚举形态会漏。
    name: '零容忍门禁 · 全大写旧仓库名',
    script: 'scripts/check-legacy-terms.mjs',
    file: 'Makefile',
    mutate: (text) => `${text}\nX=${['GUI', 'GU-OA'].join('')}\n`,
    expectPattern: /旧仓库名/,
  },
  {
    // #319 实际事故：web/node_modules 被提交成指向本机路径的符号链接，
    // 而 `statSync().isFile()` 对目录链接返回 false，门禁整条链接都没看。
    // 用例在临时 git 仓库里自建，不碰真实暂存区（见下方 legacy-symlink 分支）。
    name: '零容忍门禁 · 符号链接目标（node_modules 事故）',
    script: 'scripts/check-legacy-terms.mjs',
    special: 'legacy-symlink',
  },
  {
    // package.json 是 JSON，字符串追加会破坏语法，所以走正则替换而不是 append。
    name: 'Playwright 版本一致性',
    script: 'web/scripts/check-test-tooling.mjs',
    file: 'web/package.json',
    mutate: (text) => {
      const next = text.replace(/("@playwright\/test":\s*")[^"]+(")/, '$1^1.64.0$2')
      return next === text ? null : next
    },
    redMessage: '版本改为范围区间后仍然通过',
    expectPattern: /精确版本/,
  },
]

const failures = []

const greenTargets = new Set(cases.map((item) => item.script))
for (const script of greenTargets) {
  const failure = expectGreen({ name: script, script })
  if (failure) failures.push(failure)
}

for (const item of cases) {
  if (item.special === 'legacy-symlink') {
    // 在**临时 git 仓库**里造一条指向旧仓库路径的符号链接并 git add，再跑门禁。
    // 不在真实仓库里 add：`git rm --cached` 的清理一旦被 SIGINT/SIGKILL 打断，
    // 就会留下脏暂存区，干扰正在进行的开发（复审指出）。
    // 门禁的 root 相对自身文件解析，所以这里复制脚本本身到临时仓库再跑。
    const tmp = mkdtempSync(join(tmpdir(), 'self-test-legacy-'))
    const cleanGitEnv = { ...process.env }
    delete cleanGitEnv.GIT_DIR
    delete cleanGitEnv.GIT_INDEX_FILE
    delete cleanGitEnv.GIT_WORK_TREE
    try {
      execFileSync('git', ['init', '-q'], { cwd: tmp, env: cleanGitEnv })
      // 脚本的 root 是 `dirname(自身) / '..'`，所以必须放在临时仓库的 scripts/ 下，
      // 这样 root 才解析到临时仓库根，而不是 tmpdir 的父目录。
      mkdirSync(join(tmp, 'scripts'))
      const scriptCopy = join(tmp, 'scripts', 'check-legacy-terms.mjs')
      copyFileSync(resolve(root, item.script), scriptCopy)
      const linkRel = 'legacy-link'
      symlinkSync(`/Users/nobody/${['gui', 'gu-oa'].join('')}/web/node_modules`, join(tmp, linkRel))
      execFileSync('git', ['add', '-f', linkRel], { cwd: tmp, env: cleanGitEnv })
      const result = spawnSync('node', [scriptCopy], { cwd: tmp, env: cleanGitEnv, encoding: 'utf8' })
      const stdout = result.stdout + result.stderr
      if (result.status === 0) {
        failures.push(`✗ ${item.name}：指向旧仓库路径的符号链接未被拦下`)
      } else if (!/符号链接目标含旧品牌词/.test(stdout)) {
        failures.push(`✗ ${item.name}：变红但未指名符号链接目标\n${stdout.slice(0, 400)}`)
      }
    } catch (error) {
      failures.push(`✗ ${item.name}：用例自身失败 —— ${error.message}`)
    } finally {
      rmSync(tmp, { recursive: true, force: true })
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
