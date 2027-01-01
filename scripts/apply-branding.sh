#!/usr/bin/env bash
# 把对外显示名 HyperCeiler 换成 澎湃OS4（构建期在源码树里做，幂等）
#
# 两处：
#   library/core/src/main/res/values/strings_app.xml  app_name          -> APK 的 label
#   library/libhook/src/main/res/values/strings.xml   library_app_name  -> hook 侧显示名
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

APP_NAME="${HYP_APP_NAME:-澎湃OS4}"
# 旧品牌名拆两段，避免脚本自身被替换
OLD_BRAND="${HYP_OLD_BRAND:-Hyper}""Ceiler"

python3 - "$ROOT" "$APP_NAME" "$OLD_BRAND" <<'PY'
import os
import re
import sys

root, app_name, old_brand = sys.argv[1:4]

targets = [
    ("library/core/src/main/res/values/strings_app.xml", "app_name"),
    ("library/libhook/src/main/res/values/strings.xml", "library_app_name"),
]

changed = 0
for rel, key in targets:
    path = os.path.join(root, rel)
    if not os.path.isfile(path):
        print(f"[warn] 缺少文件 {rel}")
        continue
    text = open(path, encoding="utf-8").read()
    pattern = re.compile(r'(<string name="' + re.escape(key) + r'"[^>]*>)' + re.escape(old_brand) + r'(</string>)')
    new, n = pattern.subn(lambda m: m.group(1) + app_name + m.group(2), text)
    if n == 0:
        if f">{app_name}</string>" in text and f'name="{key}"' in text:
            print(f"[ok] {rel}: {key} 已是 {app_name}")
        else:
            print(f"[warn] {rel}: 没找到 {key} 的 {old_brand} 写法")
        continue
    open(path, "w", encoding="utf-8", newline="").write(new)
    changed += 1
    print(f"[ok] {rel}: {key} -> {app_name}")

# APK 文件名前缀
g = os.path.join(root, "app/build.gradle.kts")
if os.path.isfile(g):
    text = open(g, encoding="utf-8").read()
    wrong = 'val apkId = "%s"' % old_brand
    right = 'val apkId = "PengPaiOS4"'
    if wrong in text:
        open(g, "w", encoding="utf-8", newline="").write(text.replace(wrong, right))
        changed += 1
        print("[ok] app/build.gradle.kts: apkId -> PengPaiOS4")
    elif right in text:
        print("[ok] app/build.gradle.kts: apkId 已是 PengPaiOS4")

# 4) 去掉首启「协议与声明」的验证码步骤（勾选即同意，不再弹输入框）
MARK = "澎湃OS4: 验证码步骤已去掉"
terms = None
for base, dirs, names in os.walk(os.path.join(root, "library/provision/src/main/java")):
    dirs[:] = [d for d in dirs if d not in {"build", ".gradle"}]
    if "TermsAndStatementFragment.java" in names:
        terms = os.path.join(base, "TermsAndStatementFragment.java")
        break

if terms and os.path.isfile(terms):
    text = open(terms, encoding="utf-8").read()
    if MARK in text:
        print("[ok] 协议页验证码已是去掉状态")
    else:
        old_call = """                    showVerificationDialog(success -> {
                        if (success) {
                            handleNextClick();
                            mAgreeCheckBox.setChecked(true);
                        }
                    });"""
        new_call = """                    // 澎湃OS4: 验证码步骤已去掉，勾选即视为同意
                    mAgreeCheckBox.setChecked(true);
                    handleNextClick();"""
        old_head = "    private void showVerificationDialog(VerificationCallback callback) {"
        new_head = """    private void showVerificationDialog(VerificationCallback callback) {
        // 澎湃OS4: 不再弹验证码输入框，直接放行
        callback.onResult(true);
    }

    private void showVerificationDialogUnused(VerificationCallback callback) {"""
        touched = False
        if old_call in text:
            text = text.replace(old_call, new_call, 1)
            touched = True
        if old_head in text:
            text = text.replace(old_head, new_head, 1)
            touched = True
        if touched:
            open(terms, "w", encoding="utf-8", newline="").write(text)
            changed += 1
            print("[ok] 协议页验证码步骤已去掉")
        else:
            print("[warn] 协议页里没找到验证码调用，可能需要手动核对")
else:
    print("[warn] 没找到 TermsAndStatementFragment.java")

print(f"[ok] 应用名改动 {changed} 个文件")

# 复核
bad = []
for rel, key in targets:
    path = os.path.join(root, rel)
    if not os.path.isfile(path):
        continue
    line = [ln for ln in open(path, encoding="utf-8") if f'name="{key}"' in ln]
    if not line or app_name not in line[0]:
        bad.append(rel)
if bad:
    print("[error] 复核失败：", ", ".join(bad))
    sys.exit(1)
print("[ok] 复核：两处显示名都已是 " + app_name)
PY

echo "[ok] 应用名改造完成"