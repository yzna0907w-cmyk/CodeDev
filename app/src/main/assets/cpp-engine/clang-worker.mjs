// CodeDev local C/C++ runner.
// Clang/LLD is loaded from the app-private toolchain directory; source never leaves the device.
const CLANG_BASE = new URL('../cpp-clang/', import.meta.url).href;
const MAX_OUTPUT = 160000;
let clangRuntime = null;
let outputLength = 0;

function emit(stream, text) {
  if (!text || outputLength >= MAX_OUTPUT) return;
  outputLength += text.length;
  if (outputLength > MAX_OUTPUT) text = text.slice(0, Math.max(0, MAX_OUTPUT - (outputLength - text.length))) + "\n[output truncated]\n";
  self.postMessage({ type: 'output', stream, text });
}

function wasiHost(stdinText) {
  const encoder = new TextEncoder();
  const input = encoder.encode(stdinText || '');
  let inputOffset = 0;
  let memory;
  const decoders = { 1: new TextDecoder(), 2: new TextDecoder() };
  const errno = { success: 0, badf: 8, inval: 28, nosys: 52, spipe: 70 };
  const view = () => new DataView(memory.buffer);
  const bytes = () => new Uint8Array(memory.buffer);
  const args = [encoder.encode("main\0")];

  function putStrings(items, pointers, buffer) {
    let offset = buffer;
    items.forEach((item, index) => {
      view().setUint32(pointers + index * 4, offset, true);
      bytes().set(item, offset);
      offset += item.length;
    });
    return errno.success;
  }
  function readIovecs(pointer, count) {
    const result = [];
    for (let i = 0; i < count; i++) {
      const base = pointer + i * 8;
      result.push([view().getUint32(base, true), view().getUint32(base + 4, true)]);
    }
    return result;
  }

  const calls = {
    args_sizes_get(countPtr, sizePtr) {
      view().setUint32(countPtr, args.length, true);
      view().setUint32(sizePtr, args.reduce((sum, item) => sum + item.length, 0), true);
      return errno.success;
    },
    args_get: (pointers, buffer) => putStrings(args, pointers, buffer),
    environ_sizes_get(countPtr, sizePtr) {
      view().setUint32(countPtr, 0, true);
      view().setUint32(sizePtr, 0, true);
      return errno.success;
    },
    environ_get: () => errno.success,
    fd_write(fd, iovPointer, count, writtenPointer) {
      if (fd !== 1 && fd !== 2) return errno.badf;
      let written = 0;
      for (const [pointer, length] of readIovecs(iovPointer, count)) {
        const text = decoders[fd].decode(bytes().subarray(pointer, pointer + length), { stream: true });
        emit(fd === 1 ? 'stdout' : 'stderr', text);
        written += length;
      }
      view().setUint32(writtenPointer, written, true);
      return errno.success;
    },
    fd_read(fd, iovPointer, count, readPointer) {
      if (fd !== 0) return errno.badf;
      let read = 0;
      for (const [pointer, length] of readIovecs(iovPointer, count)) {
        const chunk = input.subarray(inputOffset, inputOffset + length);
        bytes().set(chunk, pointer);
        inputOffset += chunk.length;
        read += chunk.length;
        if (chunk.length < length) break;
      }
      view().setUint32(readPointer, read, true);
      return errno.success;
    },
    fd_close: (fd) => fd <= 2 ? errno.success : errno.badf,
    fd_seek: () => errno.spipe,
    fd_fdstat_get(fd, pointer) {
      if (fd > 2) return errno.badf;
      view().setUint8(pointer, 2);
      view().setUint16(pointer + 2, 0, true);
      view().setBigUint64(pointer + 8, 0n, true);
      view().setBigUint64(pointer + 16, 0n, true);
      return errno.success;
    },
    fd_prestat_get: () => errno.badf,
    fd_prestat_dir_name: () => errno.badf,
    clock_res_get(_id, pointer) {
      view().setBigUint64(pointer, 1000n, true);
      return errno.success;
    },
    clock_time_get(id, _precision, pointer) {
      if (id > 3) return errno.inval;
      const now = id === 0 ? BigInt(Date.now()) * 1000000n : BigInt(Math.round(performance.now() * 1000000));
      view().setBigUint64(pointer, now, true);
      return errno.success;
    },
    random_get(pointer, length) {
      for (let offset = 0; offset < length; offset += 65536) {
        crypto.getRandomValues(bytes().subarray(pointer + offset, pointer + Math.min(length, offset + 65536)));
      }
      return errno.success;
    },
    sched_yield: () => errno.success,
    proc_exit(code) { throw new Error("CODEDEV_WASI_EXIT:" + code); }
  };

  return {
    imports: {
      wasi_snapshot_preview1: new Proxy(calls, {
        get(target, key) { return target[key] || (() => errno.nosys); }
      })
    },
    start(instance) {
      memory = instance.exports.memory;
      try {
        instance.exports._start();
        return 0;
      } catch (error) {
        if (String(error?.message || error).startsWith("CODEDEV_WASI_EXIT:")) {
          return Number(String(error.message).split(":").pop()) || 0;
        }
        throw error;
      } finally {
        for (const fd of [1, 2]) {
          const tail = decoders[fd].decode();
          if (tail) emit(fd === 1 ? "stdout" : "stderr", tail);
        }
      }
    }
  };
}

function sourceFiles(data, language) {
  const extensionSet = language === 'c'
    ? new Set(['c'])
    : new Set(['cc', 'cpp', 'cxx']);
  const files = {};
  for (const [path, content] of Object.entries(data.files || {})) {
    const normalized = String(path).replaceAll('\\', '/');
    if (!normalized || normalized.startsWith('/') || normalized.split('/').some(part => part === '..')) {
      throw new Error('Invalid project source path: ' + path);
    }
    files[normalized] = String(content);
  }
  const active = String(data.entryPath || (language === 'c' ? 'main.c' : 'main.cpp'));
  files[active] = String(data.code || files[active] || '');
  const sources = Object.keys(files).filter(path => extensionSet.has(path.split('.').pop().toLowerCase()));
  if (!sources.length) throw new Error('No .c, .cc, .cpp or .cxx source files were found in this project. Open a source file, not only a header.');
  return { files, sources, active };
}

async function run(data) {
  outputLength = 0;
  self.postMessage({ type: 'status', status: 'preparing' });
  const language = data.language === 'c' ? 'c' : 'cpp';
  const { files, sources } = sourceFiles(data, language);
  const standard = language === 'c' ? '-std=c17' : '-std=c++20';
  const flags = [standard, '-O2', '-Wall', '-fno-color-diagnostics'];
  if (language === 'cpp') flags.push('-fno-exceptions');
  const includeDirs = [...new Set(Object.keys(files).map(path => path.includes('/') ? path.slice(0, path.lastIndexOf('/')) : '.'))];
  includeDirs.forEach(path => flags.push('-I', path));

  if (!clangRuntime) {
    self.postMessage({ type: 'status', status: 'loading' });
    clangRuntime = await import(CLAnG_BUNDLE_URL());
    if (typeof clangRuntime.runClang !== 'function') {
      throw new Error('The installed Clang package does not expose its documented runClang API.');
    }
    // Preload the compiler's WebAssembly resources before compiling the first project.
    await clangRuntime.runClang();
  }

  const compilerOptions = {
    stdout: bytes => {
      if (bytes) emit('compiler', new TextDecoder().decode(bytes));
    },
    stderr: bytes => {
      if (bytes) emit('compiler', new TextDecoder().decode(bytes));
    },
    decodeASCII: false,
    fetchProgress: progress => self.postMessage({ type: 'progress', done: progress?.doneLength || 0, total: progress?.totalLength || 0 })
  };

  // YoWASP's Clang driver is more reliable when each translation unit is compiled
  // independently and the resulting object files are linked in a second invocation.
  const objectFiles = {};
  for (const [index, sourcePath] of sources.entries()) {
    const objectName = `codedev-object-${index}.o`;
    self.postMessage({ type: 'status', status: `compiling ${index + 1}/${sources.length}` });
    const compiled = await clangRuntime.runClang(
      [language === 'c' ? 'clang' : 'clang++', ...flags, '-c', sourcePath, '-o', objectName],
      files,
      compilerOptions
    );
    const objectFile = compiled?.[objectName];
    if (!(objectFile instanceof Uint8Array)) {
      throw new Error(`Clang did not produce an object file for ${sourcePath}.`);
    }
    objectFiles[objectName] = objectFile;
  }

  self.postMessage({ type: 'status', status: 'linking' });
  const linkFiles = { ...files, ...objectFiles };
  const linkArgs = [language === 'c' ? 'clang' : 'clang++', ...Object.keys(objectFiles)];
  if (language === 'c') linkArgs.push('-lm');
  linkArgs.push('-o', 'codedev-program.wasm');
  const linked = await clangRuntime.runClang(linkArgs, linkFiles, compilerOptions);
  const binary = linked?.['codedev-program.wasm'];
  if (!(binary instanceof Uint8Array)) {
    throw new Error('Clang linker did not produce codedev-program.wasm.');
  }

  self.postMessage({ type: 'status', status: 'running' });
  const wasi = wasiHost(String(data.stdin || ''));
  const instance = await WebAssembly.instantiate(await WebAssembly.compile(binary), wasi.imports);
  const exitCode = wasi.start(instance);
  self.postMessage({ type: 'done', exitCode });
}

function CLAnG_BUNDLE_URL() {
  return new URL('../cpp-clang/gen/bundle.js', import.meta.url).href;
}

self.onmessage = event => {
  if (event.data?.type !== 'run') return;
  run(event.data).catch(error => {
    emit('stderr', String(error?.message || error) + '\\n');
    self.postMessage({ type: 'done', exitCode: 1 });
  });
};
