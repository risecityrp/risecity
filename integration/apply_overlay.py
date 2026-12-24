#!/usr/bin/env python3
"""Apply the original Rise City UI to an authorized local Legacy Android checkout.
No external assets or runtime libraries are downloaded by this script.
The original checkout is never modified; the target must not exist.
"""
from __future__ import annotations
import argparse
import json
from pathlib import Path
import re
import shutil
from urllib.parse import urlsplit

HERE = Path(__file__).resolve().parent
ROOT = HERE.parent
PACKAGE = "com.risecity.mobile"
NAMESPACE = "com.nexion.online"
JAVA_DIR = Path("app/src/main/java")
RES = Path("app/src/main/res")
API = "com/nexion/launcher/api/Api.java"
INSTALL = "com/nexion/launcher/activity/InstallActivity.java"

def exactly(text, pattern, replacement, label):
    value, count = re.subn(pattern, lambda _: replacement, text)
    if count != 1:
        raise ValueError(f"{label}: expected one occurrence; got {count}. Source differs from verified base.")
    return value

def find_java(root, relative):
    wanted = Path(relative).name
    prefix = {
        "Api.java": NAMESPACE.replace(".online", ".launcher.api"),
        "InstallActivity.java": NAMESPACE.replace(".online", ".launcher.activity"),
    }[wanted]
    found = [p for p in (root / JAVA_DIR).rglob(wanted)
             if f"package {prefix};" in p.read_text(encoding="utf-8")]
    if len(found) != 1:
        raise ValueError(f"Expected a single {prefix}.{wanted}, found {len(found)}")
    return found[0]

def https(value):
    p = urlsplit(value)
    if p.scheme != "https" or not p.netloc or p.username or p.password or p.fragment or re.search(r'[\s"\\]',value):
        raise ValueError("Expected an HTTPS URL without credentials or fragments")
    return value

def java_string(value):
    return json.dumps(value, ensure_ascii=True)

def verify_firebase(path):
    data=json.loads(path.read_text(encoding="utf-8"))
    packages=[x.get("client_info",{}).get("android_client_info",{}).get("package_name")
              for x in data.get("client",[])]
    if PACKAGE not in packages:
        raise ValueError(f"Firebase configuration does not include {PACKAGE}")

def apply(source, output, cache_url, cache_hash, cache_size, update_url, lock_url, google_services):
    source=source.resolve();output=output.resolve()
    if output.exists() or source in output.parents or output == source:
        raise ValueError("Output must be a new directory outside the source checkout")
    cache_url=https(cache_url);update_url=https(update_url);lock_url=https(lock_url)
    if not re.fullmatch(r"[a-fA-F0-9]{64}",cache_hash) or not 0 < cache_size < 2147483648:
        raise ValueError("Cache needs SHA-256 and exact bytes under 2 GiB for this version of the original installer")
    # Refuse an accidental mix of the two known incompatible input formats.
    meta=json.loads((ROOT/"client-releases.json").read_text())
    for entry in meta["releases"]:
        if cache_url==entry["url"] or cache_hash.lower()==entry["sha256"]:
            raise ValueError("The current Rise City ZIP is not a verified complete classic-runtime cache")
    gradle=(source/"app/build.gradle").read_text(encoding="utf-8")
    if not re.search(r"namespace\s+['\"]com\.nexion\.online['\"]",gradle):
        raise ValueError("Unexpected Java/JNI namespace; inspect the source before adapting it")
    if "com.google.gms.google-services" in gradle:
        if google_services is None:
            raise ValueError("A Firebase config authorized for com.risecity.mobile is required by this source")
        verify_firebase(google_services)
    # Validate source files before copying any material.
    find_java(source, API);find_java(source, INSTALL)
    for path in ("app/src/main/AndroidManifest.xml","app/src/main/cpp/CMakeLists.txt","app/src/main/res/layout/activity_main.xml"):
        if not (source/path).is_file(): raise ValueError(f"Missing {path}")
    def ignore(directory,names):
        return [n for n in names if n in {".git",".gradle","build","local.properties","google-services.json",
                 "music","loading_bg.opus","loading_bg.mp3"} or n.endswith((".apk",".aab",".jks",".keystore"))]
    try:
        shutil.copytree(source,output,ignore=ignore,symlinks=False)
        app=output/"app"
        f=app/"build.gradle"
        s=exactly(gradle,r'applicationId\s+["\']com\.nexion\.online["\']',f'applicationId "{PACKAGE}"',"applicationId")
        s=exactly(s,r"versionCode\s+\d+","versionCode 102","versionCode")
        s=exactly(s,r'versionName\s+["\'][^"\']+["\']','versionName "1.0.0"',"versionName")
        f.write_text(s,encoding="utf-8")
        if google_services: shutil.copyfile(google_services, app/"google-services.json")
        f=app/"src/main/AndroidManifest.xml";s=f.read_text(encoding="utf-8")
        s=exactly(s,r'android:label="@string/app_name"','android:label="Rise City"',"label")
        s=exactly(s,r'android:icon="@mipmap/ic_launcher"','android:icon="@drawable/rc_brand_icon"',"icon")
        s=exactly(s,r'android:roundIcon="@mipmap/ic_launcher_round"','android:roundIcon="@drawable/rc_brand_icon"',"round icon")
        # The gameplay activity is reached from the original, preserved launcher.
        n, count=re.subn(r'(<activity\s+android:name="\.SAMP"[^>]*?android:exported=)"true"',r'\1"false"',s,flags=re.S)
        if count!=1: raise ValueError("Expected original SAMP activity declaration")
        f.write_text(n,encoding="utf-8")
        # Keep Java package and JNI namespace. Only update literal Android storage paths.
        for base in (output/JAVA_DIR,app/"src/main/cpp/samp"):
            for p in base.rglob("*"):
                if not p.is_file() or p.suffix not in {".java",".cpp",".c",".cc",".h",".hpp"}: continue
                try: st=p.read_text(encoding="utf-8")
                except UnicodeDecodeError: continue
                new=st.replace("/Android/data/com.nexion.online/",f"/Android/data/{PACKAGE}/")
                if new!=st: p.write_text(new,encoding="utf-8")
        f=find_java(output,API);s=f.read_text(encoding="utf-8")
        for name,url in (("GAME_CACHE_ZIP",cache_url),("LAUNCHER_UPDATE_URL",update_url),("CLIENT_LOCK_URL",lock_url)):
            s=exactly(s,rf'public static final String {name}\s*=\s*[^;]+;',
                       f"public static final String {name} = {java_string(url)};",name)
        s=exactly(s,r'public static final String GAME_CACHE_ZIP\s*=\s*[^;]+;',
            f'public static final String GAME_CACHE_ZIP = {java_string(cache_url)};\n'
            f'    public static final long RISE_CACHE_BYTES = {cache_size}L;\n'
            f'    public static final String RISE_CACHE_SHA256 = "{cache_hash.lower()}";',"cache integrity")
        f.write_text(s,encoding="utf-8")
        f=find_java(output,INSTALL);s=f.read_text(encoding="utf-8")
        anchor='long extractedTotalBytes = extractZipWithProgress(zipFile, outputDir);'
        s=exactly(s,re.escape(anchor),
                  'verifyRiseCache(zipFile);\n                '+anchor,"verify before extraction")
        anchor='private long extractZipWithProgress(File zipFile, File outputDir) throws Exception {'
        helper='''    private void verifyRiseCache(File archive) throws Exception {
        if (archive.length() != Api.RISE_CACHE_BYTES) throw new IOException("Tamanho do cache inválido.");
        java.security.MessageDigest md = java.security.MessageDigest.getInstance("SHA-256");
        try (java.io.InputStream in = new java.io.BufferedInputStream(new java.io.FileInputStream(archive))) {
            byte[] buffer = new byte[262144]; int count;
            while ((count = in.read(buffer)) != -1) md.update(buffer, 0, count);
        }
        StringBuilder hex = new StringBuilder(64);
        for (byte b : md.digest()) hex.append(String.format(java.util.Locale.ROOT, "%02x", b & 255));
        if (!Api.RISE_CACHE_SHA256.equals(hex.toString())) throw new IOException("SHA-256 do cache inválido.");
    }

    '''
        s=exactly(s,re.escape(anchor),helper+anchor,"integrity helper")
        anchor='private BaseDownloadTask createDownloadTask(String url, String path) {'
        helper='''private TransferEstimate riseEstimate;
    private synchronized String riseRemaining(long done, long total) {
        long now = android.os.SystemClock.elapsedRealtime();
        if (riseEstimate == null) riseEstimate = new TransferEstimate(now, done);
        long speed = riseEstimate.update(now, done);
        if (speed <= 0 || total < done) return "Calculando tempo...";
        long seconds = (total - done + speed - 1) / speed;
        if (seconds >= 3600) return String.format(java.util.Locale.ROOT, "~%dh %02dm", seconds / 3600, seconds / 60 % 60);
        if (seconds >= 60) return String.format(java.util.Locale.ROOT, "~%dm %02ds", seconds / 60, seconds % 60);
        return "~" + seconds + "s";
    }

    '''
        s=exactly(s,re.escape(anchor),helper+anchor,"ETA helper")
        s=exactly(s,r'updateInstallProgress\("Atualizando arquivos", "cache\.zip",',
                  'updateInstallProgress("Baixando arquivos", riseRemaining(soFarBytes, totalBytes),',"ETA display")
        f.write_text(s,encoding="utf-8")
        estimate=(ROOT/"android/app/src/main/java/com/risecity/mobile/TransferEstimate.java").read_text()
        f.with_name("TransferEstimate.java").write_text(estimate.replace("package com.risecity.mobile;","package com.nexion.launcher.activity;"),encoding="utf-8")
        for p in (HERE/"overlay/res").rglob("*.xml"):
            dest=output/RES/p.relative_to(HERE/"overlay/res")
            dest.parent.mkdir(parents=True,exist_ok=True);shutil.copyfile(p,dest)
        dest=output/RES/"drawable-nodpi";dest.mkdir(exist_ok=True)
        for original, target in (("rise_logo.png","rc_brand_logo.png"),("rise_coast.webp","rc_brand_coast.webp"),("rise_app_icon.webp","rc_brand_icon.webp")):
            shutil.copyfile(ROOT/"android/app/src/main/res/drawable-nodpi"/original,dest/target)
        # Preserve existing checks and partner launcher flow; user must audit remote
        # endpoints, dependency licenses and authorized game resources before release.
        (output/"RISE_INTEGRATION_REVIEW.txt").write_text(
            "Rise City original UI applied. Java/JNI namespace retained.\n"
            "Verify all runtime and cache rights, remaining service endpoints, music/assets and ABI compatibility.\n"
            "The authorized classic cache must contain complete game data; the existing ReSA ZIP is not a substitute.\n"
            "No native/runtime device test was performed by this overlay script.\n",encoding="utf-8")
    except Exception:
        if output.exists(): shutil.rmtree(output)
        raise

def main():
    p=argparse.ArgumentParser(description=__doc__)
    p.add_argument("--source",type=Path,required=True)
    p.add_argument("--output",type=Path,required=True)
    p.add_argument("--cache-url",required=True)
    p.add_argument("--cache-sha256",required=True)
    p.add_argument("--cache-bytes",type=int,required=True)
    p.add_argument("--update-url",required=True)
    p.add_argument("--client-lock-url",required=True)
    p.add_argument("--google-services",type=Path)
    p.add_argument("--authorized-runtime",action="store_true",help="Confirm the local source, libraries and cache are authorized for this use")
    a=p.parse_args()
    if not a.authorized_runtime:p.error("Use only an authorized local source, runtime and complete cache")
    apply(a.source,a.output,a.cache_url,a.cache_sha256,a.cache_bytes,a.update_url,a.client_lock_url,a.google_services)
    print("Overlay applied to new checkout. Review and build with the partner's Gradle toolchain.")
if __name__=="__main__":main()
