import assert from 'node:assert/strict';
import * as clang from '@yowasp/clang';
import { createCodeDevWasi } from '../app/src/main/assets/cpp-engine/wasi-host.mjs';

const progress = ({ doneLength, totalLength }) => {
  if (totalLength > 0) {
    process.stdout.write(`\rDownloading Clang runtime: ${Math.round(doneLength * 100 / totalLength)}%`);
  }
};

const collect = target => chunk => {
  if (chunk) target(chunk instanceof Uint8Array ? new TextDecoder().decode(chunk) : String(chunk));
};

async function runCompiler(args, files, label) {
  let stdout = '';
  let stderr = '';
  const outputs = await clang.runClang(args, files, {
    stdout: collect(chunk => { stdout += chunk; }),
    stderr: collect(chunk => { stderr += chunk; }),
    fetchProgress: progress,
    decodeASCII: false
  });
  return { outputs, stdout, stderr, label };
}

async function executeWasm(wasm, { stdin = '', expectedOutput, expectedExitCode = 0, label }) {
  let programOutput = '';
  const wasi = createCodeDevWasi({
    stdin,
    write(_fd, text) { programOutput += text; }
  });
  const module = await WebAssembly.compile(wasm);
  const instance = await WebAssembly.instantiate(module, wasi.imports);
  const exitCode = wasi.start(instance);
  assert.equal(exitCode, expectedExitCode, `${label}: unexpected process exit code`);
  assert.equal(programOutput, expectedOutput, `${label}: unexpected program output`);
  console.log(`PASS ${label}`);
}

async function compileAndRun({
  label,
  driver,
  flags,
  sources,
  outputName,
  stdin = '',
  expectedOutput,
  expectedExitCode = 0
}) {
  const { outputs, stderr } = await runCompiler(
    [driver, ...flags, ...Object.keys(sources), '-o', outputName],
    sources,
    label
  );
  const wasm = outputs[outputName];
  assert.ok(wasm instanceof Uint8Array, `${label}: compiler did not produce ${outputName}. ${stderr}`);
  await executeWasm(wasm, { stdin, expectedOutput, expectedExitCode, label });
}

async function compileMultiFileAndRun({
  label,
  driver,
  flags,
  sources,
  sourcePaths,
  outputName,
  expectedOutput
}) {
  const objects = {};
  for (const [index, sourcePath] of sourcePaths.entries()) {
    const objectName = `codedev-object-${index}.o`;
    const { outputs, stderr } = await runCompiler(
      [driver, ...flags, '-c', sourcePath, '-o', objectName],
      sources,
      `${label} compile ${sourcePath}`
    );
    assert.ok(outputs[objectName] instanceof Uint8Array,
      `${label}: failed to compile ${sourcePath}. ${stderr}`);
    objects[objectName] = outputs[objectName];
  }

  const linkFiles = { ...sources, ...objects };
  const linkArgs = [driver, ...Object.keys(objects)];
  if (driver === 'clang') linkArgs.push('-lm');
  linkArgs.push('-o', outputName);
  const { outputs, stderr } = await runCompiler(linkArgs, linkFiles, `${label} link`);
  const wasm = outputs[outputName];
  assert.ok(wasm instanceof Uint8Array, `${label}: linker did not produce ${outputName}. ${stderr}`);
  await executeWasm(wasm, { expectedOutput, label });
}

console.log('Preparing pinned YoWASP Clang runtime…');
await clang.runClang();
console.log('\nRunning CodeDev WASI host smoke tests…');

await compileAndRun({
  label: 'C17 single-file compile and stdout',
  driver: 'clang',
  flags: ['-std=c17', '-O2', '-Wall', '-I.'],
  sources: {
    'main.c': `#include <stdio.h>
int main(void) {
  puts("CODEDEV_C_SMOKE_OK");
  return 0;
}`
  },
  outputName: 'smoke-c.wasm',
  expectedOutput: 'CODEDEV_C_SMOKE_OK\n'
});

await compileMultiFileAndRun({
  label: 'C17 multi-file project and header resolution',
  driver: 'clang',
  flags: ['-std=c17', '-O2', '-Wall', '-I.', '-I', 'src', '-I', 'src/math'],
  sourcePaths: ['src/main.c', 'src/math/helper.c'],
  sources: {
    'src/main.c': `#include <stdio.h>
#include "math/helper.h"
int main(void) {
  printf("MULTI_FILE_C=%d\\n", add_values(19, 23));
  return 0;
}`,
    'src/math/helper.c': `#include "helper.h"
int add_values(int left, int right) { return left + right; }
`,
    'src/math/helper.h': `#ifndef CODEDEV_HELPER_H
#define CODEDEV_HELPER_H
int add_values(int left, int right);
#endif
`
  },
  outputName: 'multi-c.wasm',
  expectedOutput: 'MULTI_FILE_C=42\n'
});

await compileAndRun({
  label: 'C17 standard input and output',
  driver: 'clang',
  flags: ['-std=c17', '-O2', '-Wall', '-I.'],
  sources: {
    'stdin.c': `#include <stdio.h>
int main(void) {
  int value = 0;
  if (scanf("%d", &value) != 1) return 4;
  printf("STDIN_VALUE=%d\\n", value);
  return 0;
}`
  },
  outputName: 'stdin-c.wasm',
  stdin: '42\n',
  expectedOutput: 'STDIN_VALUE=42\n'
});

await compileAndRun({
  label: 'C++20 single-file compile and stdout',
  driver: 'clang++',
  flags: ['-std=c++20', '-O2', '-Wall', '-fno-exceptions', '-I.'],
  sources: {
    'main.cpp': `#include <cstdio>
int main() {
  std::puts("CODEDEV_CPP_SMOKE_OK");
  return 0;
}`
  },
  outputName: 'smoke-cpp.wasm',
  expectedOutput: 'CODEDEV_CPP_SMOKE_OK\n'
});

await compileMultiFileAndRun({
  label: 'C++20 multi-file project and header resolution',
  driver: 'clang++',
  flags: ['-std=c++20', '-O2', '-Wall', '-fno-exceptions', '-I.', '-I', 'src', '-I', 'src/math'],
  sourcePaths: ['src/main.cpp', 'src/math/value.cpp'],
  sources: {
    'src/main.cpp': `#include <cstdio>
#include "math/value.hpp"
int main() {
  std::printf("MULTI_FILE_CPP=%d\\n", answer());
  return 0;
}`,
    'src/math/value.cpp': `#include "value.hpp"
int answer() { return 42; }
`,
    'src/math/value.hpp': `#pragma once
int answer();
`
  },
  outputName: 'multi-cpp.wasm',
  expectedOutput: 'MULTI_FILE_CPP=42\n'
});

await compileAndRun({
  label: 'WASI non-zero process exit code',
  driver: 'clang',
  flags: ['-std=c17', '-O2', '-Wall', '-I.'],
  sources: { 'exit.c': 'int main(void) { return 7; }' },
  outputName: 'exit.wasm',
  expectedOutput: '',
  expectedExitCode: 7
});

let compileError = null;
let errorOutput = '';
try {
  await clang.runClang(
    ['clang', '-std=c17', 'broken.c', '-o', 'broken.wasm'],
    { 'broken.c': 'int main( { this is not valid C }' },
    {
      stdout: collect(chunk => { errorOutput += chunk; }),
      stderr: collect(chunk => { errorOutput += chunk; }),
      decodeASCII: false
    }
  );
} catch (error) {
  compileError = error;
}
assert.ok(compileError instanceof clang.Exit, 'Invalid C source should fail with the Clang Exit error');
assert.equal(compileError.code, 1, 'Invalid C source should report a compiler failure code');
assert.ok(errorOutput.length > 0, 'Invalid C source should return compiler diagnostics');
console.log('PASS compiler diagnostics for invalid C source');

console.log('CODEDEV_C_CPP_WASI_SMOKE_OK');
