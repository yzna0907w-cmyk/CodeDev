// Minimal WASI Preview 1 host for CodeDev's sandboxed C/C++ WebAssembly programs.
// It intentionally provides only standard input/output, clocks, randomness and process exit.
// Filesystem, networking, process spawning and other host capabilities are unavailable.
export class CodeDevWasiExit extends Error {
  constructor(code) { super(String(code)); this.code = code; }
}

export function createCodeDevWasi(options) {
  let memory = null;
  let inputOffset = 0;
  const encoder = new TextEncoder();
  const input = encoder.encode(options.stdin || '');
  const outputDecoders = { 1: new TextDecoder(), 2: new TextDecoder() };
  const argv = [encoder.encode('codedev\\0')];
  const success = 0, badf = 8, inval = 28, nosys = 52, spipe = 70;
  const data = () => new Uint8Array(memory.buffer);
  const view = () => new DataView(memory.buffer);
  const vectors = (ptr, count) => Array.from({length: count}, (_, i) => [
    view().getUint32(ptr + i * 8, true),
    view().getUint32(ptr + i * 8 + 4, true)
  ]);
  const writeStrings = (items, ptrs, buffer) => {
    let offset = buffer;
    items.forEach((item, i) => {
      view().setUint32(ptrs + i * 4, offset, true);
      data().set(item, offset);
      offset += item.length;
    });
    return success;
  };
  const api = {
    args_sizes_get(argc, size) {
      view().setUint32(argc, argv.length, true);
      view().setUint32(size, argv.reduce((sum, item) => sum + item.length, 0), true);
      return success;
    },
    args_get: (ptrs, buffer) => writeStrings(argv, ptrs, buffer),
    environ_sizes_get(count, size) {
      view().setUint32(count, 0, true);
      view().setUint32(size, 0, true);
      return success;
    },
    environ_get: () => success,
    fd_write(fd, iov, count, writtenPtr) {
      if (fd !== 1 && fd !== 2) return badf;
      let written = 0;
      for (const [ptr, len] of vectors(iov, count)) {
        options.write(fd, outputDecoders[fd].decode(data().subarray(ptr, ptr + len), {stream: true}));
        written += len;
      }
      view().setUint32(writtenPtr, written, true);
      return success;
    },
    fd_read(fd, iov, count, readPtr) {
      if (fd !== 0) return badf;
      let read = 0;
      for (const [ptr, len] of vectors(iov, count)) {
        const part = input.subarray(inputOffset, inputOffset + len);
        data().set(part, ptr);
        inputOffset += part.length;
        read += part.length;
        if (part.length < len) break;
      }
      view().setUint32(readPtr, read, true);
      return success;
    },
    fd_close: fd => fd <= 2 ? success : badf,
    fd_seek: () => spipe,
    fd_fdstat_get(fd, ptr) {
      if (fd > 2) return badf;
      view().setUint8(ptr, 2);
      view().setUint16(ptr + 2, 0, true);
      view().setBigUint64(ptr + 8, 0n, true);
      view().setBigUint64(ptr + 16, 0n, true);
      return success;
    },
    fd_prestat_get: () => badf,
    fd_prestat_dir_name: () => badf,
    clock_res_get(_id, ptr) { view().setBigUint64(ptr, 1000n, true); return success; },
    clock_time_get(id, _precision, ptr) {
      if (id > 3) return inval;
      const time = id === 0 ? BigInt(Date.now()) * 1000000n : BigInt(Math.round(performance.now() * 1e6));
      view().setBigUint64(ptr, time, true);
      return success;
    },
    random_get(ptr, length) {
      for (let offset = 0; offset < length; offset += 65536) {
        crypto.getRandomValues(data().subarray(ptr + offset, ptr + Math.min(length, offset + 65536)));
      }
      return success;
    },
    sched_yield: () => success,
    proc_exit(code) { throw new CodeDevWasiExit(code); }
  };
  return {
    imports: { wasi_snapshot_preview1: new Proxy(api, {get: (target, key) => target[key] || (() => nosys)}) },
    start(instance) {
      memory = instance.exports.memory;
      try { instance.exports._start(); return 0; }
      catch (error) {
        if (error instanceof CodeDevWasiExit) return error.code;
        throw error;
      } finally {
        for (const fd of [1, 2]) {
          const tail = outputDecoders[fd].decode();
          if (tail) options.write(fd, tail);
        }
      }
    }
  };
}
