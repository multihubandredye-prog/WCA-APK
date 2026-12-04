#!/usr/bin/env python3
"""Build an Android arm64 WCA core from a disposable source copy.

Requires GO and ANDROID_CC; no source files, Tasker assets or releases are changed.
WCA_FFMPEG_BIN must name the prepared FFmpeg binary at runtime.
"""
import os, pathlib, re, shutil, subprocess, sys, tempfile

root = pathlib.Path(__file__).resolve().parents[2]
out = pathlib.Path(sys.argv[1]).resolve() if len(sys.argv) == 2 else None
if out is None:
    raise SystemExit('Uso: build_core_independente.py <arquivo-de-saída>')
cc = os.environ.get('ANDROID_CC')
go = os.environ.get('GO', 'go')
if not cc or not pathlib.Path(cc).is_file():
    raise SystemExit('ANDROID_CC deve apontar para aarch64-linux-android21-clang.')
out.parent.mkdir(parents=True, exist_ok=True)
with tempfile.TemporaryDirectory(prefix='wca-core-', dir=os.environ.get('TMPDIR')) as tmp:
    src = pathlib.Path(tmp) / 'src'
    shutil.copytree(root / 'src', src, ignore=shutil.ignore_patterns('.git'))
    touched = set()
    for path in src.rglob('*.go'):
        if path.name.endswith('_test.go'):
            continue
        text = path.read_text()
        updated = text.replace('exec.LookPath("ffmpeg")', 'wcaFFmpegPath()')
        updated = updated.replace('exec.Command("ffmpeg",', 'wcaFFmpegCmd(')
        updated = updated.replace('exec.Command("ffmpeg")', 'wcaFFmpegCmd()')
        updated = re.sub(r'exec\.CommandContext\(([^,]+),\s*"ffmpeg",', r'wcaFFmpegCmdCtx(\1,', updated)
        if updated != text:
            path.write_text(updated)
            touched.add(path.parent)
    wrapper = '''package %s
import ("context"; "errors"; "os"; "os/exec"; "path/filepath")
func wcaFFmpegPath() (string, error) {
 p := os.Getenv("WCA_FFMPEG_BIN")
 if !filepath.IsAbs(p) { return "", errors.New("WCA_FFMPEG_BIN is unavailable") }
 info, err := os.Stat(p); if err != nil || !info.Mode().IsRegular() { return "", errors.New("WCA_FFMPEG_BIN is unavailable") }; return p, nil
}
func wcaFFmpegCmd(args ...string) *exec.Cmd { p, _ := wcaFFmpegPath(); return exec.Command("/system/bin/linker64", append([]string{p, "ffmpeg"}, args...)...) }
func wcaFFmpegCmdCtx(ctx context.Context, args ...string) *exec.Cmd { p, _ := wcaFFmpegPath(); return exec.CommandContext(ctx, "/system/bin/linker64", append([]string{p, "ffmpeg"}, args...)...) }
'''
    for directory in touched:
        package = re.search(r'^package\s+(\w+)', next(directory.glob('*.go')).read_text(), re.M).group(1)
        (directory / 'wca_ffmpeg_independente.go').write_text(wrapper % package)
    env = os.environ.copy()
    env.update(GOOS='android', GOARCH='arm64', CGO_ENABLED='1', CC=cc)
    subprocess.run([go, 'build', '-p', '2', '-trimpath', '-ldflags=-s -w', '-o', str(out), '.'], cwd=src, env=env, check=True)
print('Núcleo gerado:', out)
