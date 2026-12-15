import assert from 'node:assert/strict';
import { WASI } from 'node:wasi';
import { runClang } from '@yowasp/clang';

const progress = ({ doneLength, totalLength }) => {
  if (totalLength > 0) {
    process.stdout.write(`\\rDownloading Clang runtime: ${Math.round(doneLength * 100 / totalLength)}%`);
  }
};

console.log('Preparing pinned YoWASP Clang runtime…');
await runClang(undefined, undefined, { fetchProgress: progress });
console.log('\\nCompiling C smoke test…');

async function compileAndRun({ driver, file, source, output, flags = [] }) {
  const files = await runClang(
    [driver, ...flags, file, '-o', output],
    { [file]: source },
    { fetchProgress: progress, decodeASCII: false }
  );
  const binary = files[output];
  assert.ok(binary instanceof Uint8Array, `${driver} did not produce ${output}`);
  const wasi = new WASI({
    version: 'preview1',
    args: [output],
    env: {},
    preopens: {},
    returnOnExit: true
  });
  const module = await WebAssembly.compile(binary);
  const instance = await WebAssembly.instantiate(module, wasi.wasiImport);
  const exitCode = wasi.start(instance);
  assert.equal(exitCode, 0, `${driver} smoke program exited with ${exitCode}`);
}

await compileAndRun({
  driver: 'clang',
  file: 'smoke.c',
  output: 'smoke-c.wasm',
  flags: ['-std=c17', '-O2', '-Wall'],
  source: '#include <stdio.h>\\nint main(void) { puts("CODEDEV_C_SMOKE_OK"); return 0; }'
});
console.log('C smoke test passed.');

console.log('Compiling C++ smoke test…');
await compileAndRun({
  driver: 'clang++',
  file: 'smoke.cpp',
  output: 'smoke-cpp.wasm',
  flags: ['-std=c++20', '-O2', '-Wall', '-fno-exceptions'],
  source: '#include <cstdio>\\nint main() { std::puts("CODEDEV_CPP_SMOKE_OK"); return 0; }'
});
console.log('C++ smoke test passed.');
