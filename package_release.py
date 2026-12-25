"""组装离线安装包。运行前在项目根目录执行 gradle clean build。"""

from pathlib import Path
import hashlib
import re
import sys
import zipfile

ROOT = Path(__file__).resolve().parent
RESOURCES = ROOT / "resources"
PACKS = (
    "cloudx_fishing",
    "cloudx_fishing_atlas",
    "cloudx_fishing_baits",
    "cloudx_fishing_hidden",
    "cloudx_fishing_hud",
    "cloudx_fishing_rods",
    "cloudx_fishing_tutorial",
)
ASSET_TYPES = {".yml", ".json", ".png", ".mcmeta", ".ogg", ".vsh", ".fsh"}
DOCS = (
    "README.md",
    "README.en.md",
    "CHANGELOG.md",
    "docs/operations.md",
    "docs/contributors.md",
    "docs/validation.md",
    "docs/assets/cloudfishing.png",
    "docs/assets/hidden-fish.png",
    "docs/assets/version.svg",
    "docs/assets/minecraft.svg",
    "docs/assets/craftengine.svg",
    "docs/assets/java.svg",
    "docs/assets/waters.svg",
    "docs/assets/species.svg",
    "docs/assets/tutorial.png",
    "docs/assets/rod-motion.webp",
    "docs/assets/baits.png",
    "lib/DEPENDENCIES.md",
    "lib/JOML-LICENSE.txt",
    "docs/organization/CONTRIBUTING.zh-CN.md",
    "docs/organization/MIGRATION.md",
)


def plugin():
    properties = (ROOT / "gradle.properties").read_text(encoding="utf-8")
    match = re.search(r"^pluginVersion=([0-9]+\.[0-9]+\.[0-9]+)$", properties, re.M)
    if not match:
        raise ValueError("gradle.properties 中缺少三段式 pluginVersion")
    version = match.group(1)
    jar = ROOT / "build" / "libs" / f"CloudFishing-{version}.jar"
    with zipfile.ZipFile(jar) as archive:
        manifest = archive.read("plugin.yml").decode("utf-8")
        if f"version: '{version}'" not in manifest:
            raise ValueError("Jar 版本与 gradle.properties 不一致，请重新构建")
        for entry in archive.namelist():
            if entry.endswith(".class") and not entry.startswith("org/cloudxmc/fishing/"):
                raise ValueError(f"Jar 包含非业务类 {entry}")
    return jar


def collect(jar):
    # 仅从项目内的资源目录和已构建 Jar 收集，不扫描服务器目录。
    entries = {f"plugins/{jar.name}": jar}
    for name in PACKS:
        folder = RESOURCES / name
        if not (folder / "pack.yml").is_file() or not (folder / "resourcepack").is_dir():
            raise ValueError(f"资源目录不完整 {name}")
        for path in sorted(folder.rglob("*")):
            if not path.is_file() or path.suffix not in ASSET_TYPES:
                continue
            relative = path.relative_to(RESOURCES)
            if path.resolve() != path or "tins" in relative.parts:
                raise ValueError(f"发现链接或旧罐体资源 {relative}")
            entries[f"plugins/CraftEngine/resources/{relative.as_posix()}"] = path
    for doc in DOCS:
        entries[doc] = ROOT / doc
    return entries


def contents(name, path):
    if path.suffix not in {".md", ".txt"}:
        return path.read_bytes()
    # 仅统一随包文档的换行，避免 Git 检出设置改变压缩包校验值。
    text = path.read_text(encoding="utf-8")
    # CE 安装路径与仓库不同，解压后图片和署名链接也应能离线打开。
    if name in {"README.md", "README.en.md"}:
        text = text.replace('src="resources/', 'src="plugins/CraftEngine/resources/')
    elif name == "docs/contributors.md":
        text = text.replace("](../resources/", "](../plugins/CraftEngine/resources/")
    return text.encode("utf-8")


def main():
    jar = plugin()
    entries = collect(jar)
    target = ROOT / "build" / "distributions" / f"{jar.stem}.zip"
    target.parent.mkdir(parents=True, exist_ok=True)
    temp = target.with_suffix(".zip.tmp")
    try:
        with zipfile.ZipFile(temp, "w", zipfile.ZIP_DEFLATED, compresslevel=6) as archive:
            for name, path in entries.items():
                # 固定时间和权限，使同一批文件在不同工作区中打出的清单一致。
                info = zipfile.ZipInfo(name)
                info.create_system = 3
                info.external_attr = 0o100644 << 16
                archive.writestr(info, contents(name, path), compress_type=zipfile.ZIP_DEFLATED)
        with zipfile.ZipFile(temp) as archive:
            if set(archive.namelist()) != set(entries) or archive.testzip() is not None:
                raise ValueError("安装包完整性检查失败")
        temp.replace(target)
    finally:
        temp.unlink(missing_ok=True)
    print(target)
    print("SHA256", hashlib.sha256(target.read_bytes()).hexdigest())


if __name__ == "__main__":
    try:
        main()
    except (OSError, ValueError, KeyError, zipfile.BadZipFile) as exc:
        sys.exit(f"打包失败，检查资源并先运行 gradle clean build。{exc}")
