#!/usr/bin/env bash
# 把 HyperCeiler 的包名整体换成 com.PengPaiOS4.app（构建期在源码树里做，幂等）
#
# 换的四类写法：
#   点号形式（applicationId / namespace / import / 字符串）
#   斜杠形式（aidl 引用、proguard、资源路径）
#   JNI 静态命名（Java_xxx / extern "C" 导出，下划线拼接）
#   目录 src/main/{java,aidl}/<点号换斜杠> 整段迁移
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

# 默认旧包名拆成两段写，避免脚本自身在替换时被改掉
OLD_PKG="${HYP_OLD_PKG:-com.sevtinge.hyper}""ceiler"
NEW_PKG="${HYP_NEW_PKG:-com.PengPaiOS4.app}"

python3 - "$ROOT" "$OLD_PKG" "$NEW_PKG" <<'PY'
import os
import sys

root, old_pkg, new_pkg = sys.argv[1:4]
old_path = old_pkg.replace(".", "/")
new_path = new_pkg.replace(".", "/")
old_jni = old_pkg.replace(".", "_")
new_jni = new_pkg.replace(".", "_")

SKIP_DIRS = {".git", "build", ".gradle", ".idea", "node_modules", ".cxx", "scripts"}
BIN_EXT = {
    ".png", ".jpg", ".jpeg", ".webp", ".gif", ".ico", ".ttf", ".otf", ".so",
    ".apk", ".jar", ".aar", ".dex", ".keystore", ".jks", ".zip", ".bin",
    ".webp", ".mp3", ".mp4", ".pdf", ".svg",
}

moved = []
files = 0
hits = 0


def move_dirs():
    for base, dirs, _files in os.walk(root):
        dirs[:] = [d for d in dirs if d not in SKIP_DIRS]
        tail = os.path.join(*old_path.split("/"))
        if not base.endswith(os.sep + tail) and base != os.path.join(root, tail):
            # 只处理以 old_path 结尾的目录，避免重复搬运子目录
            if not base.endswith(tail):
                continue
        if os.path.basename(base) != "hyperceiler":
            continue
        src = base
        dst = os.path.join(os.path.dirname(os.path.dirname(src)), *new_path.split("/")) \
            if False else src.replace(old_path, new_path)
        if src == dst or not os.path.isdir(src):
            continue
        os.makedirs(os.path.dirname(dst), exist_ok=True)
        if os.path.isdir(dst):
            for name in os.listdir(src):
                os.replace(os.path.join(src, name), os.path.join(dst, name))
            os.rmdir(src)
        else:
            os.rename(src, dst)
        moved.append(os.path.relpath(dst, root))
        # 收拾变空的父层 com/sevtinge
        parent = os.path.dirname(src)
        try:
            if os.path.isdir(parent) and not os.listdir(parent):
                os.rmdir(parent)
        except OSError:
            pass


def replace_all():
    global files, hits
    for base, dirs, names in os.walk(root):
        dirs[:] = [d for d in dirs if d not in SKIP_DIRS]
        for name in names:
            if os.path.splitext(name)[1].lower() in BIN_EXT:
                continue
            path = os.path.join(base, name)
            try:
                if os.path.getsize(path) > 8 * 1024 * 1024:
                    continue
                raw = open(path, "rb").read()
            except OSError:
                continue
            if old_pkg.encode() not in raw and old_path.encode() not in raw and old_jni.encode() not in raw:
                continue
            text = raw.decode("utf-8", errors="surrogateescape")
            cnt = text.count(old_pkg) + text.count(old_path) + text.count(old_jni)
            text = text.replace(old_jni, new_jni).replace(old_pkg, new_pkg).replace(old_path, new_path)
            open(path, "w", encoding="utf-8", errors="surrogateescape", newline="").write(text)
            files += 1
            hits += cnt


move_dirs()
replace_all()

print(f"[ok] 目录迁移 {len(moved)} 处")
for m in moved[:8]:
    print("    ", m)
print(f"[ok] 文本替换 {files} 个文件，命中 {hits} 次")
print(f"[ok] {old_pkg} -> {new_pkg}")

leftover = []
for base, dirs, names in os.walk(root):
    dirs[:] = [d for d in dirs if d not in SKIP_DIRS]
    for name in names:
        if os.path.splitext(name)[1].lower() in BIN_EXT:
            continue
        path = os.path.join(base, name)
        try:
            raw = open(path, "rb").read()
        except OSError:
            continue
        if old_pkg.encode() in raw or old_path.encode() in raw or old_jni.encode() in raw:
            leftover.append(os.path.relpath(path, root))
if leftover:
    print(f"[error] 旧包名残留 {len(leftover)} 处")
    for p in leftover[:20]:
        print("    ", p)
    sys.exit(1)
print("[ok] 复核通过：旧包名 0 处")
PY

check() {
  local file="$1" needle="$2" label="$3"
  if grep -Fq -- "$needle" "$file"; then
    echo "[ok] $label"
  else
    echo "[error] $label 未命中：$file 里没有 $needle"
    exit 1
  fi
}

check "app/build.gradle.kts" 'namespace = "com.PengPaiOS4.app"' "app namespace"
check "library/libhook/src/main/resources/META-INF/xposed/java_init.list" \
      "com.PengPaiOS4.app.libhook.base.XposedInitEntry" "LSPosed java_init 入口"
check "library/libhook/build.gradle.kts" 'namespace = "com.PengPaiOS4.app.libhook"' "libhook namespace"

# 外部依赖坐标保护：hyperceiler-expansion 发布在上游私有 maven，group 必须保持上游写法，
# 否则会去找 com.PengPaiOS4.app:hyperceiler-expansion 而解析不到
python3 - "$ROOT" "$OLD_PKG" "$NEW_PKG" <<'PY2'
import os
import sys

root, old_pkg, new_pkg = sys.argv[1:4]
fixes = [
    ("gradle/libs.versions.toml",
     '"%s:hyperceiler-expansion"' % new_pkg,
     '"%s:hyperceiler-expansion"' % old_pkg),
    ("settings.gradle.kts",
     'includeGroup("%s")' % new_pkg,
     'includeGroup("%s")' % old_pkg),
]
for rel, wrong, right in fixes:
    path = os.path.join(root, rel)
    if not os.path.isfile(path):
        print(f"[warn] 缺少 {rel}")
        continue
    text = open(path, encoding="utf-8").read()
    if wrong in text:
        open(path, "w", encoding="utf-8", newline="").write(text.replace(wrong, right))
        print(f"[ok] {rel}: 外部依赖坐标还原为 {right}")
    else:
        print(f"[ok] {rel}: 已是 {right}")

# hyperceiler-expansion 这个外部库的类包名仍是上游的，引用要跟着上游走
dot_wrong, dot_right = new_pkg + ".expansion", old_pkg + ".expansion"
slash_wrong, slash_right = new_pkg.replace(".", "/") + "/expansion", old_pkg.replace(".", "/") + "/expansion"
touched = 0
for base, dirs, names in os.walk(root):
    dirs[:] = [d for d in dirs if d not in {".git", "build", ".gradle", ".idea", ".cxx", "scripts"}]
    for name in names:
        if os.path.splitext(name)[1].lower() in {".png", ".jpg", ".webp", ".so", ".apk", ".jar", ".dex"}:
            continue
        path = os.path.join(base, name)
        try:
            text = open(path, encoding="utf-8", errors="surrogateescape").read()
        except OSError:
            continue
        if dot_wrong in text or slash_wrong in text:
            new_text = text.replace(dot_wrong, dot_right).replace(slash_wrong, slash_right)
            open(path, "w", encoding="utf-8", errors="surrogateescape", newline="").write(new_text)
            touched += 1
print(f"[ok] 外部库包引用还原 {touched} 个文件")
PY2


echo "[ok] 包名改造完成"